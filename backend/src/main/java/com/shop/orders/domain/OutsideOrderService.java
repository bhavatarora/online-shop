package com.shop.orders.domain;

import com.shop.catalogue.CatalogueApi;
import com.shop.customer.CustomerApi;
import com.shop.customer.CustomerApi.DeliveryAddress;
import com.shop.delivery.DeliveryApi;
import com.shop.inventory.InsufficientStockException;
import com.shop.inventory.InventoryApi;
import com.shop.inventory.StockLine;
import com.shop.orders.ActorType;
import com.shop.orders.OrderNotice;
import com.shop.orders.OrderSource;
import com.shop.orders.OrderStatus;
import com.shop.orders.OutsideOrdersApi;
import com.shop.orders.domain.OrderData.Item;
import com.shop.payments.PaymentMethod;
import com.shop.payments.PaymentsApi;
import com.shop.shared.AccountLock;
import com.shop.shared.ApiError.FieldError;
import com.shop.shared.ApiException;
import com.shop.shared.ErrorCode;
import com.shop.shared.IdempotencyKey;
import com.shop.shared.Ids;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
class OutsideOrderService implements OutsideOrdersApi {

  private static final int ATTEMPTS = 3;
  private static final long MIN_TOTAL_PAISE = 100;

  private final OrderStore orderStore;
  private final CheckoutService checkoutService;
  private final CatalogueApi catalogueApi;
  private final CustomerApi customerApi;
  private final DeliveryApi deliveryApi;
  private final InventoryApi inventoryApi;
  private final PaymentsApi paymentsApi;
  private final AccountLock accountLock;
  private final TransactionTemplate transactionTemplate;
  private final Clock clock;
  private final OrderNotices orderNotices;

  OutsideOrderService(
      OrderStore orderStore, CheckoutService checkoutService, CatalogueApi catalogueApi, CustomerApi customerApi,
      DeliveryApi deliveryApi, InventoryApi inventoryApi, PaymentsApi paymentsApi, AccountLock accountLock,
      TransactionTemplate transactionTemplate, Clock clock, OrderNotices orderNotices) {
    this.orderStore = orderStore;
    this.checkoutService = checkoutService;
    this.catalogueApi = catalogueApi;
    this.customerApi = customerApi;
    this.deliveryApi = deliveryApi;
    this.inventoryApi = inventoryApi;
    this.paymentsApi = paymentsApi;
    this.accountLock = accountLock;
    this.transactionTemplate = transactionTemplate;
    this.clock = clock;
    this.orderNotices = orderNotices;
  }

  /** What makes a repeated key the same request. */
  private record SameRequest(PaymentMethod method, long totalPaise) {}

  private record NotSold(List<UUID> variantIds) {}

  private record MethodRefused(String reason) {}

  @Override
  @Transactional(readOnly = true)
  public OutsideOrderQuote quote(List<OutsideOrderLine> items, String pinCode, PaymentMethod paymentMethod, long discountPaise) {
    List<OutsideOrderLine> lines = checkLines(items);
    Map<UUID, CatalogueApi.Item> products = catalogueApi.items(lines.stream().map(OutsideOrderLine::variantId).toList());
    Map<UUID, Integer> available = inventoryApi.available(products.keySet(), null);
    List<OutsideOrderQuoteLine> quoted = new ArrayList<>();
    long itemsTotal = 0;
    for (OutsideOrderLine line : lines) {
      CatalogueApi.Item p = products.get(line.variantId());
      if (p == null) {
        continue;
      }
      int free = available.getOrDefault(p.variantId(), 0);
      LineProblem problem = !p.sold() ? LineProblem.NOT_SOLD : free < line.quantity() ? LineProblem.NOT_ENOUGH : null;
      quoted.add(new OutsideOrderQuoteLine(p.variantId(), p.name(), p.size(), p.colour(), p.sku(), p.mrpPaise(), p.pricePaise(),
          line.quantity(), free, problem));
      itemsTotal += p.pricePaise() * line.quantity();
    }
    long charge = deliveryApi.chargePaise(itemsTotal);
    long total = itemsTotal - discountPaise + charge;
    List<Warning> warnings = new ArrayList<>();
    if (pinCode != null && !pinCode.isBlank() && !deliveryApi.delivers(pinCode.trim())) {
      warnings.add(Warning.AREA_NOT_SERVED);
    }
    if (paymentMethod == PaymentMethod.COD) {
      if (!paymentsApi.codEnabled()) {
        warnings.add(Warning.COD_DISABLED);
      } else if (!paymentsApi.codOffered(total)) {
        warnings.add(Warning.ABOVE_COD_LIMIT);
      }
    }
    return new OutsideOrderQuote(quoted, itemsTotal, discountPaise, charge, total, warnings);
  }

  /** At least one item, each at most once, from 1 to 1,000 of it. */
  private static List<OutsideOrderLine> checkLines(List<OutsideOrderLine> items) {
    List<FieldError> errors = new ArrayList<>();
    if (items == null || items.isEmpty()) {
      throw ApiException.validation(List.of(new FieldError("items", "Add at least one item")));
    }
    Set<UUID> seen = new HashSet<>();
    for (int i = 0; i < items.size(); i++) {
      OutsideOrderLine line = items.get(i);
      if (line == null || line.variantId() == null || !seen.add(line.variantId())) {
        errors.add(new FieldError("items[" + i + "].variantId", "Choose each item once"));
      } else if (line.quantity() < 1 || line.quantity() > MAX_QUANTITY) {
        errors.add(new FieldError("items[" + i + "].quantity", "From 1 to " + MAX_QUANTITY));
      }
    }
    if (!errors.isEmpty()) {
      throw ApiException.validation(errors);
    }
    return items;
  }

  @Override
  public String place(UUID key, Request request, UUID actorId) {
    checkForm(request);
    for (int attempt = 1; ; attempt++) {
      try {
        return transactionTemplate.execute(tx -> placeOnce(key, request, actorId));
      } catch (DuplicateKeyException | PessimisticLockingFailureException e) {
        // The random number was taken, or two transactions blocked each other.
        if (attempt == ATTEMPTS) {
          throw e;
        }
      }
    }
  }

  /** The mistakes that need no database, all at once. */
  private static void checkForm(Request r) {
    List<FieldError> errors = new ArrayList<>();
    if ((r.accountId() == null) == (r.newCustomer() == null)) {
      errors.add(new FieldError("customer", "Choose a customer or add a new one"));
    }
    if (r.source() == null || r.source() == OrderSource.WEBSITE) {
      errors.add(new FieldError("source", "Choose where the order came from"));
    }
    if (r.paymentMethod() != PaymentMethod.COD && r.paymentMethod() != PaymentMethod.DIRECT) {
      errors.add(new FieldError("paymentMethod", "Choose cash on delivery or paid directly"));
    }
    if (r.paymentMethod() == PaymentMethod.DIRECT && (r.paymentReference() == null || r.paymentReference().isBlank())) {
      errors.add(new FieldError("paymentReference", "Enter the reference of the payment"));
    }
    if (r.discountPaise() < 0) {
      errors.add(new FieldError("discountPaise", "The discount cannot be negative"));
    }
    String reason = r.discountReason() == null ? "" : r.discountReason().trim();
    if (r.discountPaise() > 0 && reason.isEmpty()) {
      errors.add(new FieldError("discountReason", "Enter why there is a discount"));
    } else if (reason.length() > 200) {
      errors.add(new FieldError("discountReason", "At most 200 characters"));
    }
    if (r.address() == null) {
      errors.add(new FieldError("address", "Enter the delivery address"));
    }
    if (!errors.isEmpty()) {
      throw ApiException.validation(errors);
    }
    checkLines(r.items());
  }

  private String placeOnce(UUID key, Request r, UUID actorId) {
    // A new customer has no account to lock yet, so the key itself is locked: a repeated request waits for the first.
    accountLock.lock(key);
    OrderData before = orderStore.byCheckoutKey(key).orElse(null);
    if (before != null) {
      if (r.accountId() != null && !before.accountId().equals(r.accountId())) {
        throw new ApiException(ErrorCode.KEY_REUSED);
      }
      IdempotencyKey.requireSameRequest(new SameRequest(before.paymentMethod(), before.totalPaise()),
          new SameRequest(r.paymentMethod(), r.expectedTotalPaise()));
      return before.number();
    }

    DeliveryAddress address = customerApi.checkAddress(r.address());
    if (r.accountId() != null) {
      customerApi.find(r.accountId()).orElseThrow(ApiException::notFound);
      accountLock.lock(r.accountId());
    }
    OutsideOrderQuote quote = quote(r.items(), address.pinCode(), r.paymentMethod(), r.discountPaise());
    checkItems(r.items(), quote);
    if (r.discountPaise() > quote.itemsTotalPaise()) {
      throw ApiException.validation(List.of(new FieldError("discountPaise", "At most the total of the items")));
    }
    if (quote.totalPaise() < MIN_TOTAL_PAISE) {
      throw ApiException.validation(List.of(new FieldError("discountPaise", "The order total must be at least ₹1")));
    }
    if (quote.totalPaise() != r.expectedTotalPaise()) {
      throw new ApiException(ErrorCode.TOTAL_CHANGED, "The total has changed", quote);
    }
    if (quote.warnings().contains(Warning.COD_DISABLED)) {
      throw new ApiException(ErrorCode.PAYMENT_METHOD_NOT_ALLOWED, "Cash on delivery is switched off",
          new MethodRefused("DISABLED"));
    }
    if (!r.overrideLimits()) {
      if (quote.warnings().contains(Warning.AREA_NOT_SERVED)) {
        throw new ApiException(ErrorCode.AREA_NOT_SERVED);
      }
      if (quote.warnings().contains(Warning.ABOVE_COD_LIMIT)) {
        throw new ApiException(ErrorCode.PAYMENT_METHOD_NOT_ALLOWED, "Above the cash limit",
            new MethodRefused("ABOVE_COD_LIMIT"));
      }
    }

    UUID accountId = r.accountId() != null ? r.accountId()
        : customerApi.createAccountByAdmin(r.newCustomer().name(), r.newCustomer().phone(), r.newCustomer().email(), actorId);
    return save(key, r, actorId, accountId, address, quote);
  }

  /** Items that are unknown or not sold refuse the order; so does too little stock, which is never overridden. */
  private static void checkItems(List<OutsideOrderLine> lines, OutsideOrderQuote quote) {
    Set<UUID> known = new HashSet<>();
    List<UUID> notSold = new ArrayList<>();
    List<UUID> tooFew = new ArrayList<>();
    for (OutsideOrderQuoteLine q : quote.items()) {
      known.add(q.variantId());
      if (q.problem() == LineProblem.NOT_SOLD) {
        notSold.add(q.variantId());
      } else if (q.problem() == LineProblem.NOT_ENOUGH) {
        tooFew.add(q.variantId());
      }
    }
    lines.stream().map(OutsideOrderLine::variantId).filter(id -> !known.contains(id)).forEach(notSold::add);
    if (!notSold.isEmpty()) {
      throw new ApiException(ErrorCode.ITEM_NOT_SOLD, "Not sold: " + notSold, new NotSold(notSold));
    }
    if (!tooFew.isEmpty()) {
      throw new InsufficientStockException(tooFew);
    }
  }

  private String save(UUID key, Request r, UUID actorId, UUID accountId, DeliveryAddress address, OutsideOrderQuote quote) {
    Instant now = clock.instant();
    UUID id = Ids.newId();
    UUID reservationId = inventoryApi.reserve(id, null,
        quote.items().stream().map(q -> new StockLine(q.variantId(), q.quantity())).toList());
    inventoryApi.confirm(reservationId);
    OrderData order = new OrderData(id, CheckoutService.newNumber(now), accountId, r.source(), OrderStatus.CONFIRMED,
        r.paymentMethod(), quote.itemsTotalPaise(), quote.discountPaise(), quote.deliveryChargePaise(), quote.totalPaise(),
        address, checkoutService.returnPolicy(), reservationId, null, null, null, null, key, now);
    String reason = r.discountPaise() > 0 ? r.discountReason().trim() : null;
    orderStore.insert(order, null, reason, actorId);
    for (OutsideOrderQuoteLine q : quote.items()) {
      orderStore.insertItem(order, new Item(Ids.newId(), q.variantId(), q.name(), q.size(), q.colour(), q.sku(), q.mrpPaise(),
          q.pricePaise(), q.quantity()));
    }
    orderStore.addHistory(id, null, OrderStatus.CONFIRMED, r.overrideLimits() && !quote.warnings().isEmpty()
        ? "Entered with limits overridden: " + quote.warnings() : null, ActorType.ADMIN, actorId);
    UUID paymentId = r.paymentMethod() == PaymentMethod.COD
        ? paymentsApi.startCod(id, accountId, order.number(), order.totalPaise())
        : paymentsApi.recordDirect(id, accountId, order.number(), order.totalPaise(), r.paymentReference(), actorId);
    orderStore.setPayment(id, paymentId);
    // Paid directly: the customer is told the order is placed and paid; cash: that it is confirmed.
    orderNotices.publish(order, r.paymentMethod() == PaymentMethod.DIRECT ? OrderNotice.Type.PLACED : OrderNotice.Type.CONFIRMED);
    return order.number();
  }
}
