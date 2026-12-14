package com.shop.orders.domain;

import com.shop.customer.IndianState;
import com.shop.delivery.DeliveryApi;
import com.shop.delivery.Shipment;
import com.shop.delivery.ShipmentStatus;
import com.shop.orders.ActorType;
import com.shop.orders.CancelReason;
import com.shop.orders.OrderStatus;
import com.shop.orders.ReturnPolicy;
import com.shop.orders.ReturnReason;
import com.shop.orders.ReturnStatus;
import com.shop.payments.Payment;
import com.shop.payments.PaymentMethod;
import com.shop.payments.PaymentStatus;
import com.shop.payments.PaymentsApi;
import com.shop.payments.RefundReason;
import com.shop.payments.RefundStatus;
import com.shop.shared.AccountLock;
import com.shop.shared.ApiException;
import com.shop.shared.ErrorCode;
import com.shop.shared.Page;
import com.shop.shared.PageQuery;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** A customer's own orders. Another customer's order number is answered like one that does not exist. */
@Service
public class CustomerOrderService {

  private static final Logger log = LoggerFactory.getLogger(CustomerOrderService.class);
  private static final Set<OrderStatus> CANCELLABLE =
      Set.of(OrderStatus.AWAITING_PAYMENT, OrderStatus.AWAITING_CONFIRMATION, OrderStatus.CONFIRMED);

  private final OrderStore orderStore;
  private final OrderLifecycle orderLifecycle;
  private final PaymentsApi paymentsApi;
  private final DeliveryApi deliveryApi;
  private final AccountLock accountLock;
  private final JdbcClient jdbcClient;
  private final TransactionTemplate transactionTemplate;
  private final Clock clock;

  CustomerOrderService(
      OrderStore orderStore, OrderLifecycle orderLifecycle, PaymentsApi paymentsApi, DeliveryApi deliveryApi,
      AccountLock accountLock, JdbcClient jdbcClient, TransactionTemplate transactionTemplate, Clock clock) {
    this.orderStore = orderStore;
    this.orderLifecycle = orderLifecycle;
    this.paymentsApi = paymentsApi;
    this.deliveryApi = deliveryApi;
    this.accountLock = accountLock;
    this.jdbcClient = jdbcClient;
    this.transactionTemplate = transactionTemplate;
    this.clock = clock;
  }

  /** {@code itemCount} counts pieces, so 3 of one shirt are 3. */
  public record OrderRow(
      String orderNumber, Instant placedAt, OrderStatus status, PaymentMethod paymentMethod, long totalPaise, int itemCount,
      String firstItemName) {}

  public record OrderItem(
      UUID id, UUID variantId, String name,
      @Schema(types = {"string", "null"}) String size,
      @Schema(types = {"string", "null"}) String colour,
      long mrpPaise, long unitPricePaise, int quantity) {}

  public record OrderAddress(
      String recipientName, String phone, String line1,
      @Schema(types = {"string", "null"}) String line2,
      @Schema(types = {"string", "null"}) String landmark,
      String city, IndianState state, String pinCode) {}

  public record OrderShipment(
      ShipmentStatus status,
      @Schema(types = {"string", "null"}) String courierName,
      @Schema(types = {"string", "null"}) String trackingNumber,
      @Schema(types = {"string", "null"}) String trackingUrl) {}

  public record OrderRefund(
      long amountPaise, RefundReason reason, RefundStatus status,
      @Schema(types = {"string", "null"}, format = "date-time") Instant sentAt) {}

  public record OrderReturn(
      ReturnStatus status, ReturnReason reason, LocalDate reportedOn,
      @Schema(types = {"string", "null"}) String rejectionReason) {}

  public record TimelineEntry(OrderStatus status, Instant at) {}

  public enum CustomerAction { cancel, pay }

  public record Order(
      String orderNumber, Instant placedAt, OrderStatus status, PaymentMethod paymentMethod, long totalPaise, int itemCount,
      String firstItemName, List<OrderItem> items, long itemsTotalPaise, long discountPaise, long deliveryChargePaise,
      OrderAddress address, PaymentStatus paymentStatus,
      @Schema(types = {"string", "null"}, format = "date-time") Instant expiresAt,
      @Schema(types = {"string", "null"}) CancelReason cancelReason,
      @Schema(types = {"string", "null"}, format = "date") LocalDate deliveredOn,
      @Schema(types = {"object", "null"}) OrderShipment shipment,
      List<OrderRefund> refunds, List<OrderReturn> returns, ReturnPolicy returnPolicy, List<TimelineEntry> timeline,
      List<CustomerAction> allowedActions) {}

  @Transactional(readOnly = true)
  public Page<OrderRow> orders(UUID accountId, PageQuery query) {
    long total = jdbcClient.sql("select count(*) from orders.customer_order where account_id = :accountId")
        .param("accountId", accountId).query(Long.class).single();
    List<OrderRow> rows = jdbcClient.sql("""
            select o.order_number, o.created_at, o.status, o.payment_method, o.total_paise, i.pieces, i.first_name
            from orders.customer_order o
            join lateral (select sum(quantity) as pieces, (array_agg(product_name order by id))[1] as first_name
                          from orders.order_item where order_id = o.id) i on true
            where o.account_id = :accountId
            order by o.id desc limit :limit offset :offset""")
        .param("accountId", accountId).param("limit", query.size()).param("offset", query.offset())
        .query((rs, i) -> new OrderRow(rs.getString("order_number"), rs.getTimestamp("created_at").toInstant(),
            OrderStatus.valueOf(rs.getString("status")), PaymentMethod.valueOf(rs.getString("payment_method")),
            rs.getLong("total_paise"), rs.getInt("pieces"), rs.getString("first_name"))).list();
    return Page.of(rows, query, total);
  }

  @Transactional(readOnly = true)
  public Order order(UUID accountId, String number) {
    OrderData o = own(accountId, number);
    List<OrderItem> items = orderStore.items(o.id()).stream()
        .map(i -> new OrderItem(i.id(), i.variantId(), i.name(), i.size(), i.colour(), i.mrpPaise(), i.unitPricePaise(), i.quantity()))
        .toList();
    var a = o.address();
    return new Order(o.number(), o.placedAt(), o.status(), o.paymentMethod(), o.totalPaise(),
        items.stream().mapToInt(OrderItem::quantity).sum(), items.isEmpty() ? "" : items.getFirst().name(), items,
        o.itemsTotalPaise(), o.discountPaise(), o.deliveryChargePaise(),
        new OrderAddress(a.recipientName(), a.phone(), a.line1(), a.line2(), a.landmark(), a.city(), a.state(), a.pinCode()),
        paymentStatus(o), o.expiresAt(), o.cancelReason(), o.deliveredOn(),
        deliveryApi.latestShipment(o.id()).filter(s -> s.status() != ShipmentStatus.CANCELLED)
            .map(CustomerOrderService::shipment).orElse(null),
        paymentsApi.refunds(o.id()).stream()
            .map(r -> new OrderRefund(r.amountPaise(), r.reason(), r.status(), r.sentAt())).toList(),
        returns(o.id()), o.returnPolicy(),
        orderStore.timeline(o.id()).stream().map(t -> new TimelineEntry(t.status(), t.at())).toList(), allowedActions(o));
  }

  private OrderData own(UUID accountId, String number) {
    return orderStore.findOwn(number, accountId).orElseThrow(ApiException::notFound);
  }

  /** Of the payment that counts for the order, otherwise of the latest attempt. */
  private PaymentStatus paymentStatus(OrderData o) {
    List<Payment> payments = paymentsApi.payments(o.id());
    return payments.stream().filter(p -> p.id().equals(o.paymentId())).findFirst().orElseGet(payments::getLast).status();
  }

  private static OrderShipment shipment(Shipment s) {
    return new OrderShipment(s.status(), s.courierName(), s.trackingNumber(), s.trackingUrl());
  }

  private List<OrderReturn> returns(UUID orderId) {
    return jdbcClient.sql("select * from orders.return_case where order_id = :orderId order by id").param("orderId", orderId)
        .query((rs, i) -> new OrderReturn(ReturnStatus.valueOf(rs.getString("status")),
            ReturnReason.valueOf(rs.getString("reason")), rs.getObject("reported_on", LocalDate.class),
            rs.getString("rejection_reason"))).list();
  }

  private List<CustomerAction> allowedActions(OrderData o) {
    List<CustomerAction> actions = new ArrayList<>();
    if (canPay(o)) {
      actions.add(CustomerAction.pay);
    }
    if (CANCELLABLE.contains(o.status())) {
      actions.add(CustomerAction.cancel);
    }
    return actions;
  }

  private boolean canPay(OrderData o) {
    return o.status() == OrderStatus.AWAITING_PAYMENT && o.expiresAt() != null && o.expiresAt().isAfter(clock.instant());
  }

  @Transactional
  public Order cancel(UUID accountId, UUID userId, String number) {
    OrderData order = lockOwn(accountId, number);
    if (!CANCELLABLE.contains(order.status())) {
      throw new ApiException(ErrorCode.STATUS_CHANGED);
    }
    orderLifecycle.cancel(order, CancelReason.BY_CUSTOMER, null, ActorType.CUSTOMER, userId);
    return order(accountId, number);
  }

  private OrderData lockOwn(UUID accountId, String number) {
    accountLock.lock(accountId);
    return orderStore.lock(own(accountId, number).id()).orElseThrow();
  }

  /** The address of the payment page: of the open attempt, or of a new one if the last attempt failed. */
  public String payAgain(UUID accountId, String number) {
    UUID paymentId = transactionTemplate.execute(tx -> {
      OrderData order = lockOwn(accountId, number);
      if (!canPay(order)) {
        boolean tooLate = order.status() == OrderStatus.AWAITING_PAYMENT || order.cancelReason() == CancelReason.EXPIRED;
        throw new ApiException(tooLate ? ErrorCode.ORDER_EXPIRED : ErrorCode.STATUS_CHANGED);
      }
      return paymentsApi.startOnline(order.id(), accountId, order.number(), order.totalPaise());
    });
    return paymentsApi.paymentPage(paymentId);
  }

  /** Asks the provider about every attempt that is not known to be paid. */
  public Order checkPayment(UUID accountId, String number) {
    OrderData order = own(accountId, number);
    for (Payment payment : paymentsApi.payments(order.id())) {
      if (payment.method() == PaymentMethod.ONLINE && payment.status() != PaymentStatus.PAID) {
        try {
          paymentsApi.checkWithProvider(payment.id());
        } catch (RuntimeException e) {
          log.warn("Payment {} could not be checked; the regular check follows", payment.id(), e);
        }
      }
    }
    return transactionTemplate.execute(tx -> order(accountId, number));
  }
}
