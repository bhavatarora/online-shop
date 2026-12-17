package com.shop.orders.domain;

import com.shop.cart.Cart;
import com.shop.cart.Cart.CartItem;
import com.shop.cart.Cart.CartProblem;
import com.shop.cart.CartApi;
import com.shop.catalogue.CatalogueApi;
import com.shop.customer.CustomerApi;
import com.shop.customer.CustomerApi.DeliveryAddress;
import com.shop.delivery.DeliveryApi;
import com.shop.inventory.InsufficientStockException;
import com.shop.inventory.InventoryApi;
import com.shop.inventory.StockLine;
import com.shop.orders.ActorType;
import com.shop.orders.CancelReason;
import com.shop.orders.OrderNotice;
import com.shop.orders.OrderSettings;
import com.shop.orders.OrderSource;
import com.shop.orders.OrderStatus;
import com.shop.orders.ReturnPolicy;
import com.shop.orders.ReturnReason;
import com.shop.orders.domain.OrderData.Item;
import com.shop.payments.Payment;
import com.shop.payments.PaymentMethod;
import com.shop.payments.PaymentStatus;
import com.shop.payments.PaymentsApi;
import com.shop.settings.SettingsApi;
import com.shop.shared.AccountLock;
import com.shop.shared.ApiError.FieldError;
import com.shop.shared.ApiException;
import com.shop.shared.ErrorCode;
import com.shop.shared.IdempotencyKey;
import com.shop.shared.Ids;
import io.swagger.v3.oas.annotations.media.Schema;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class CheckoutService {

  private static final Logger log = LoggerFactory.getLogger(CheckoutService.class);
  private static final DateTimeFormatter NUMBER_DATE = DateTimeFormatter.ofPattern("yyMMdd").withZone(ZoneId.of("Asia/Kolkata"));
  private static final SecureRandom RANDOM = new SecureRandom();
  private static final int ATTEMPTS = 3;

  private final OrderStore orderStore;
  private final OrderLifecycle orderLifecycle;
  private final CartApi cartApi;
  private final CatalogueApi catalogueApi;
  private final CustomerApi customerApi;
  private final DeliveryApi deliveryApi;
  private final InventoryApi inventoryApi;
  private final PaymentsApi paymentsApi;
  private final SettingsApi settingsApi;
  private final AccountLock accountLock;
  private final TransactionTemplate transactionTemplate;
  private final Clock clock;
  private final OrderNotices orderNotices;

  CheckoutService(
      OrderStore orderStore, OrderLifecycle orderLifecycle, CartApi cartApi, CatalogueApi catalogueApi,
      CustomerApi customerApi, DeliveryApi deliveryApi, InventoryApi inventoryApi, PaymentsApi paymentsApi,
      SettingsApi settingsApi, AccountLock accountLock, TransactionTemplate transactionTemplate, Clock clock,
      OrderNotices orderNotices) {
    this.orderStore = orderStore;
    this.orderLifecycle = orderLifecycle;
    this.cartApi = cartApi;
    this.catalogueApi = catalogueApi;
    this.customerApi = customerApi;
    this.deliveryApi = deliveryApi;
    this.inventoryApi = inventoryApi;
    this.paymentsApi = paymentsApi;
    this.settingsApi = settingsApi;
    this.accountLock = accountLock;
    this.transactionTemplate = transactionTemplate;
    this.clock = clock;
    this.orderNotices = orderNotices;
  }

  public enum NotAllowed { DISABLED, ABOVE_COD_LIMIT }

  public record MethodOffer(
      PaymentMethod method, boolean allowed, @Schema(types = {"string", "null"}) NotAllowed reason) {}

  /** {@code areaServed} is null without an address. */
  public record Quote(
      Cart cart, long deliveryChargePaise, long totalPaise, @Schema(types = {"boolean", "null"}) Boolean areaServed,
      List<MethodOffer> paymentMethods, ReturnPolicy returnPolicy) {}

  public record PlaceOrder(UUID addressId, PaymentMethod paymentMethod, long expectedTotalPaise, String campaignSource) {}

  /** {@code paymentUrl} only for online orders that can be paid; null if the payment page could not be created yet. */
  public record PlacedOrder(
      String orderNumber, OrderStatus status, @Schema(types = {"string", "null"}) String paymentUrl) {}

  record NotSold(List<UUID> variantIds) {}

  record MethodRefused(NotAllowed reason) {}

  private record SameRequest(PaymentMethod method, long totalPaise) {}

  @Transactional(readOnly = true)
  public Quote quote(UUID accountId, UUID addressId) {
    DeliveryAddress address = addressId == null ? null
        : customerApi.address(accountId, addressId).orElseThrow(ApiException::notFound);
    return quote(cartApi.cart(accountId), address);
  }

  private Quote quote(Cart cart, DeliveryAddress address) {
    long charge = deliveryApi.chargePaise(cart.itemsTotalPaise());
    long total = cart.itemsTotalPaise() + charge;
    return new Quote(cart, charge, total, address == null ? null : deliveryApi.delivers(address.pinCode()),
        List.of(offer(PaymentMethod.ONLINE, total), offer(PaymentMethod.COD, total)), returnPolicy());
  }

  private MethodOffer offer(PaymentMethod method, long totalPaise) {
    NotAllowed reason = method == PaymentMethod.ONLINE
        ? (paymentsApi.onlineOffered() ? null : NotAllowed.DISABLED)
        : !paymentsApi.codEnabled() ? NotAllowed.DISABLED
        : !paymentsApi.codOffered(totalPaise) ? NotAllowed.ABOVE_COD_LIMIT
        : null;
    return new MethodOffer(method, reason == null, reason);
  }

  /** The policy of the shop now; each order keeps a copy of it. */
  ReturnPolicy returnPolicy() {
    return new ReturnPolicy(settingsApi.bool(OrderSettings.RETURNS_ACCEPTED),
        (int) settingsApi.number(OrderSettings.RETURN_DAYS),
        settingsApi.list(OrderSettings.RETURN_REASONS).stream().map(ReturnReason::valueOf).toList(),
        settingsApi.text(OrderSettings.RETURN_POLICY_TEXT));
  }

  /**
   * The order is saved first and the payment provider asked afterwards, so a slow provider holds neither the stock nor a
   * database connection.
   */
  public PlacedOrder place(UUID accountId, UUID userId, UUID key, PlaceOrder request) {
    if (request.paymentMethod() != PaymentMethod.ONLINE && request.paymentMethod() != PaymentMethod.COD) {
      throw invalid("paymentMethod", "Choose how to pay");
    }
    if (request.addressId() == null) {
      throw invalid("addressId", "Choose an address");
    }
    OrderData order = placeWithRetries(accountId, userId, key, request);
    return new PlacedOrder(order.number(), order.status(), paymentUrl(order));
  }

  private OrderData placeWithRetries(UUID accountId, UUID userId, UUID key, PlaceOrder request) {
    for (int attempt = 1; ; attempt++) {
      try {
        return transactionTemplate.execute(tx -> placeOnce(accountId, userId, key, request));
      } catch (DuplicateKeyException | PessimisticLockingFailureException e) {
        // The random number was taken, the key was used at the same moment, or two transactions blocked each other.
        if (attempt == ATTEMPTS) {
          throw e;
        }
      }
    }
  }

  private OrderData placeOnce(UUID accountId, UUID userId, UUID key, PlaceOrder request) {
    accountLock.lock(accountId);
    OrderData before = orderStore.byCheckoutKey(key).orElse(null);
    if (before != null) {
      if (!before.accountId().equals(accountId)) {
        throw new ApiException(ErrorCode.KEY_REUSED);
      }
      IdempotencyKey.requireSameRequest(new SameRequest(before.paymentMethod(), before.totalPaise()),
          new SameRequest(request.paymentMethod(), request.expectedTotalPaise()));
      return before;
    }

    DeliveryAddress address = customerApi.address(accountId, request.addressId()).orElseThrow(ApiException::notFound);
    Cart cart = cartApi.cart(accountId);
    checkCart(cart);
    Quote quote = quote(cart, address);
    if (!Boolean.TRUE.equals(quote.areaServed())) {
      throw new ApiException(ErrorCode.AREA_NOT_SERVED);
    }
    if (quote.totalPaise() != request.expectedTotalPaise()) {
      throw new ApiException(ErrorCode.TOTAL_CHANGED, "The total has changed", quote);
    }
    quote.paymentMethods().stream().filter(m -> m.method() == request.paymentMethod() && !m.allowed()).findFirst()
        .ifPresent(m -> {
          throw new ApiException(ErrorCode.PAYMENT_METHOD_NOT_ALLOWED, "Not allowed: " + m, new MethodRefused(m.reason()));
        });

    orderStore.unpaidOf(accountId).flatMap(orderStore::lock).filter(o -> o.status() == OrderStatus.AWAITING_PAYMENT)
        .ifPresent(o -> orderLifecycle.cancel(o, CancelReason.REPLACED, null, ActorType.SYSTEM, null));
    return save(accountId, userId, key, request, address, quote);
  }

  private static void checkCart(Cart cart) {
    if (cart.items().isEmpty()) {
      throw new ApiException(ErrorCode.CART_EMPTY);
    }
    List<UUID> notSold = cart.items().stream().filter(i -> i.problem() == CartProblem.NOT_SOLD).map(CartItem::variantId).toList();
    if (!notSold.isEmpty()) {
      throw new ApiException(ErrorCode.ITEM_NOT_SOLD, "No longer sold: " + notSold, new NotSold(notSold));
    }
    List<UUID> tooFew = cart.items().stream().filter(i -> i.problem() != null).map(CartItem::variantId).toList();
    if (!tooFew.isEmpty()) {
      throw new InsufficientStockException(tooFew);
    }
  }

  private OrderData save(
      UUID accountId, UUID userId, UUID key, PlaceOrder request, DeliveryAddress address, Quote quote) {
    boolean online = request.paymentMethod() == PaymentMethod.ONLINE;
    Instant now = clock.instant();
    Instant expiresAt = now.plus(online
        ? Duration.ofMinutes(settingsApi.number(OrderSettings.UNPAID_HOLD_MINUTES))
        : Duration.ofHours(settingsApi.number(OrderSettings.COD_CONFIRM_HOURS)));
    UUID id = Ids.newId();
    List<CartItem> items = quote.cart().items();
    UUID reservationId = inventoryApi.reserve(id, online ? accountId : null,
        items.stream().map(i -> new StockLine(i.variantId(), i.quantity())).toList());
    OrderData order = new OrderData(id, newNumber(now), accountId,
        OrderSource.WEBSITE, online ? OrderStatus.AWAITING_PAYMENT : OrderStatus.AWAITING_CONFIRMATION,
        request.paymentMethod(), quote.cart().itemsTotalPaise(), 0, quote.deliveryChargePaise(), quote.totalPaise(), address,
        quote.returnPolicy(), reservationId, null, expiresAt, null, null, key, now);
    orderStore.insert(order, campaign(request.campaignSource()), null, null);

    Map<UUID, CatalogueApi.Item> products = catalogueApi.items(items.stream().map(CartItem::variantId).toList());
    for (CartItem i : items) {
      orderStore.insertItem(order, new Item(Ids.newId(), i.variantId(), i.name(), i.size(), i.colour(),
          products.get(i.variantId()).sku(), i.mrpPaise(), i.pricePaise(), i.quantity()));
    }
    orderStore.addHistory(id, null, order.status(), null, ActorType.CUSTOMER, userId);
    if (online) {
      paymentsApi.startOnline(id, accountId, order.number(), order.totalPaise());
    } else {
      orderStore.setPayment(id, paymentsApi.startCod(id, accountId, order.number(), order.totalPaise()));
      cartApi.removeOrdered(accountId, items.stream().map(CartItem::variantId).toList());
      orderNotices.publish(order, OrderNotice.Type.PLACED);
    }
    return order;
  }

  /** yyMMdd in India and 4 random digits; a number that is taken makes the transaction start again. */
  static String newNumber(Instant now) {
    return NUMBER_DATE.format(now) + "-" + "%04d".formatted(RANDOM.nextInt(10_000));
  }

  /** If the provider does not answer, the order stays and the customer can ask for the payment page again. */
  private String paymentUrl(OrderData order) {
    if (order.status() != OrderStatus.AWAITING_PAYMENT) {
      return null;
    }
    UUID open = paymentsApi.payments(order.id()).stream().filter(p -> p.status() == PaymentStatus.PENDING)
        .map(Payment::id).findFirst().orElse(null);
    if (open == null) {
      return null;
    }
    try {
      return paymentsApi.paymentPage(open);
    } catch (RuntimeException e) {
      log.warn("No payment page for order {} yet", order.number(), e);
      return null;
    }
  }

  private static String campaign(String text) {
    String t = text == null ? "" : text.trim();
    return t.isEmpty() ? null : t.length() > 100 ? t.substring(0, 100) : t;
  }

  private static ApiException invalid(String field, String message) {
    return ApiException.validation(List.of(new FieldError(field, message)));
  }
}
