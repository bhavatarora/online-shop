package com.shop.views.web;

import com.shop.customer.CustomerApi.DeliveryAddress;
import com.shop.customer.IndianState;
import com.shop.delivery.ShipmentStatus;
import com.shop.orders.ActorType;
import com.shop.orders.AdminAction;
import com.shop.orders.AdminOrdersApi;
import com.shop.orders.AdminOrdersApi.RestockLine;
import com.shop.orders.CancelReason;
import com.shop.orders.OrderSource;
import com.shop.orders.OrderStatus;
import com.shop.orders.OutsideOrdersApi;
import com.shop.orders.OutsideOrdersApi.NewCustomer;
import com.shop.orders.OutsideOrdersApi.OutsideOrderLine;
import com.shop.orders.OutsideOrdersApi.OutsideOrderQuote;
import com.shop.orders.ReturnsApi;
import com.shop.orders.ReturnsApi.ReturnLine;
import com.shop.orders.ReturnsApi.ReturnView;
import com.shop.orders.ReturnPolicy;
import com.shop.orders.ReturnReason;
import com.shop.payments.PaymentMethod;
import com.shop.payments.PaymentStatus;
import com.shop.payments.RefundMethod;
import com.shop.payments.RefundReason;
import com.shop.payments.RefundStatus;
import com.shop.shared.ApiException;
import com.shop.shared.CurrentUser;
import com.shop.shared.IdempotencyKey;
import com.shop.shared.Page;
import com.shop.shared.PageQuery;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The admin's order screens. Lists and details are read here across the modules; every change is made by the orders
 * module, and the answer is the order as it is afterwards.
 */
@RestController
@RequestMapping("/api/v1/admin")
@Tag(name = "Admin: orders")
class AdminOrdersController {

  /** A paid order that was not delivered is highlighted after this long without a refund. */
  private static final Duration REFUND_DECISION_DUE = Duration.ofDays(7);

  private final JdbcClient jdbcClient;
  private final AdminOrdersApi adminOrdersApi;
  private final OutsideOrdersApi outsideOrdersApi;
  private final ReturnsApi returnsApi;
  private final CurrentUser currentUser;
  private final Clock clock;

  AdminOrdersController(
      JdbcClient jdbcClient, AdminOrdersApi adminOrdersApi, OutsideOrdersApi outsideOrdersApi, ReturnsApi returnsApi,
      CurrentUser currentUser, Clock clock) {
    this.jdbcClient = jdbcClient;
    this.adminOrdersApi = adminOrdersApi;
    this.outsideOrdersApi = outsideOrdersApi;
    this.returnsApi = returnsApi;
    this.currentUser = currentUser;
    this.clock = clock;
  }

  enum Attention { CONFIRM_COD, TO_PACK, TO_SHIP, NOT_DELIVERED, REFUND, RETURN, MESSAGE_FAILED }

  /** How sending an email about the order went. */
  enum MessageStatus { PENDING, SENT, FAILED }

  private static final String PAID = """
      exists (select 1 from payments.payment p where p.id = o.payment_id and p.status in ('PAID', 'COLLECTED', 'RECEIVED'))
      and not exists (select 1 from payments.refund r where r.payment_id = o.payment_id)""";

  /** Each condition reads the order as {@code o}. */
  private static final Map<Attention, String> CONDITIONS = new LinkedHashMap<>();

  static {
    CONDITIONS.put(Attention.CONFIRM_COD, "o.status = 'AWAITING_CONFIRMATION'");
    CONDITIONS.put(Attention.TO_PACK, "o.status = 'CONFIRMED'");
    CONDITIONS.put(Attention.TO_SHIP, "o.status = 'PACKED'");
    CONDITIONS.put(Attention.NOT_DELIVERED, """
        (o.status = 'NOT_DELIVERED' and ((%s)
          or (not o.restocked and (select s.status from delivery.shipment s where s.order_id = o.id
                                   order by s.id desc limit 1) = 'RETURNED')))""".formatted(PAID));
    CONDITIONS.put(Attention.REFUND, """
        exists (select 1 from payments.refund r where r.order_id = o.id
                and (r.status = 'FAILED' or (r.method = 'MANUAL' and r.status = 'REQUESTED')))""");
    CONDITIONS.put(Attention.RETURN, """
        exists (select 1 from orders.return_case rc where rc.order_id = o.id
                and rc.status in ('RECORDED', 'APPROVED', 'RECEIVED'))""");
    CONDITIONS.put(Attention.MESSAGE_FAILED, """
        exists (select 1 from notification.message_delivery m join notification.notification n on n.id = m.notification_id
                where n.order_id = o.id and m.status = 'FAILED')""");
  }

  private static final String HIGHLIGHTED =
      "(o.status = 'NOT_DELIVERED' and o.not_delivered_at <= :due and " + PAID + ")";

  private static final String FLAGS;

  static {
    StringBuilder flags = new StringBuilder();
    CONDITIONS.forEach((a, condition) -> flags.append(", (").append(condition).append(") as ").append(a.name().toLowerCase(Locale.ROOT)));
    FLAGS = flags.append(", ").append(HIGHLIGHTED).append(" as highlighted").toString();
  }

  /** {@code highlighted}: not delivered and paid for a week, and nobody has decided about a refund. */
  record AdminOrderRow(
      String orderNumber, Instant placedAt, OrderStatus status, PaymentMethod paymentMethod, OrderSource source,
      long totalPaise, int itemCount, String firstItemName, String customerName, String phone, String city,
      List<Attention> attention, boolean highlighted) {}

  record AdminOrderCustomer(
      UUID accountId,
      @Schema(types = {"string", "null"}) String name,
      @Schema(types = {"string", "null"}) String phone,
      @Schema(types = {"string", "null"}) String email) {}

  record AdminOrderAddress(
      String recipientName, String phone, String line1,
      @Schema(types = {"string", "null"}) String line2,
      @Schema(types = {"string", "null"}) String landmark,
      String city, IndianState state, String pinCode) {}

  record AdminOrderItem(
      UUID id, UUID variantId, String name,
      @Schema(types = {"string", "null"}) String size,
      @Schema(types = {"string", "null"}) String colour,
      @Schema(types = {"string", "null"}) String sku,
      long mrpPaise, long unitPricePaise, int quantity) {}

  /** {@code received}: the courier paid the cash it collected. */
  enum PaymentAction { received }

  /** {@code retry}: through the payment provider again; {@code sent}: the admin transferred it by hand. */
  enum RefundAction { retry, sent }

  /** {@code counts}: the payment that counts for the order; the others are earlier attempts or extra payments. */
  record AdminPayment(
      UUID id, PaymentMethod method, PaymentStatus status, long amountPaise, long refundedPaise, boolean counts,
      @Schema(types = {"string", "null"}) String reference,
      @Schema(types = {"string", "null"}, format = "date-time") Instant paidAt,
      @Schema(types = {"string", "null"}, format = "date-time") Instant receivedAt,
      Instant createdAt, List<PaymentAction> allowedActions) {}

  record AdminShipment(
      UUID id, ShipmentStatus status,
      @Schema(types = {"string", "null"}) String courierName,
      @Schema(types = {"string", "null"}) String trackingNumber,
      @Schema(types = {"string", "null"}) String trackingUrl,
      @Schema(types = {"string", "null"}, format = "date-time") Instant pickedUpAt,
      @Schema(types = {"string", "null"}, format = "date") LocalDate deliveredOn,
      Instant createdAt) {}

  record AdminRefund(
      UUID id, long amountPaise, RefundReason reason, RefundMethod method, RefundStatus status, int attempts,
      @Schema(types = {"string", "null"}) String transferReference,
      @Schema(types = {"string", "null"}) String failureReason,
      @Schema(types = {"string", "null"}) String approvedByName,
      @Schema(types = {"string", "null"}, format = "date-time") Instant sentAt,
      Instant createdAt, List<RefundAction> allowedActions) {}

  record AdminMessage(
      UUID id, String type, String recipient, MessageStatus status, int attempts,
      @Schema(types = {"string", "null"}) String lastError,
      @Schema(types = {"string", "null"}, format = "date-time") Instant sentAt,
      Instant createdAt) {}

  /** A note without a change of status has the same old and new status. */
  record AdminOrderHistoryEntry(
      Instant at,
      @Schema(types = {"string", "null"}) OrderStatus oldStatus,
      OrderStatus newStatus,
      @Schema(types = {"string", "null"}) String note,
      ActorType actorType, String actorName) {}

  record AdminOrder(
      String orderNumber, Instant placedAt, OrderStatus status, OrderSource source, PaymentMethod paymentMethod,
      AdminOrderCustomer customer, AdminOrderAddress address, List<AdminOrderItem> items, long itemsTotalPaise, long discountPaise,
      @Schema(types = {"string", "null"}) String discountReason,
      long deliveryChargePaise, long totalPaise,
      @Schema(types = {"string", "null"}, format = "date-time") Instant expiresAt,
      @Schema(types = {"string", "null"}) CancelReason cancelReason,
      @Schema(types = {"string", "null"}, format = "date") LocalDate deliveredOn,
      @Schema(types = {"string", "null"}, format = "date-time") Instant notDeliveredAt,
      boolean restocked,
      @Schema(types = {"string", "null"}) String campaignSource,
      ReturnPolicy returnPolicy,
      List<AdminPayment> payments, List<AdminShipment> shipments, List<AdminRefund> refunds, List<ReturnView> returns,
      List<AdminMessage> messages, List<AdminOrderHistoryEntry> history, List<Attention> attention, boolean highlighted,
      List<AdminAction> allowedActions,
      /** For the refund of a paid order that was not delivered. */
      @Schema(types = {"integer", "null"}, format = "int64") Long suggestedRefundPaise) {}

  record OrderNoteForm(String note) {}

  record BookForm(String courierName, String trackingNumber, @Schema(types = {"string", "null"}) String trackingUrl) {}

  record ShipForm(Instant pickedUpAt) {}

  record DeliverForm(LocalDate deliveredOn) {}

  record NotDeliveredForm(ShipmentStatus outcome, String note) {}

  record ResendForm(boolean replacement) {}

  record CorrectForm(
      OrderStatus toStatus, @Schema(types = {"string", "null"}, format = "date") LocalDate deliveredOn, String reason) {}

  record OutsideQuoteForm(
      List<OutsideOrderLine> items,
      @Schema(types = {"string", "null"}) String pinCode,
      @Schema(types = {"string", "null"}) PaymentMethod paymentMethod,
      @Schema(types = {"integer", "null"}, format = "int64") Long discountPaise) {}

  /** The address as typed, without an ID; {@code line2} and {@code landmark} can be empty. */
  record TypedAddress(
      String recipientName, String phone, String line1,
      @Schema(types = {"string", "null"}) String line2,
      @Schema(types = {"string", "null"}) String landmark,
      String city, IndianState state, String pinCode) {}

  record OutsideOrderForm(
      @Schema(types = {"string", "null"}, format = "uuid") UUID accountId,
      @Schema(types = {"object", "null"}) NewCustomer newCustomer,
      OrderSource source, List<OutsideOrderLine> items, TypedAddress address, PaymentMethod paymentMethod,
      @Schema(types = {"string", "null"}) String paymentReference,
      @Schema(types = {"integer", "null"}, format = "int64") Long discountPaise,
      @Schema(types = {"string", "null"}) String discountReason,
      long expectedTotalPaise, boolean overrideLimits) {}

  record RefundForm(long amountPaise) {}

  record ReturnForm(
      ReturnReason reason, @Schema(types = {"string", "null"}) String description, LocalDate reportedOn,
      List<ReturnLine> items) {}

  record RejectForm(String reason) {}

  record AcceptForm(long refundPaise) {}

  record ReferenceForm(String reference) {}

  record TransferForm(String transferReference) {}

  // Lists

  @GetMapping("/orders")
  @Operation(summary = "Orders, newest first; search in order number, name and phone; filters, and orders needing attention")
  @Transactional(readOnly = true)
  public Page<AdminOrderRow> orders(
      @RequestParam(required = false) String q, @RequestParam(required = false) OrderStatus status,
      @RequestParam(required = false) PaymentMethod paymentMethod, @RequestParam(required = false) OrderSource source,
      @RequestParam(required = false) UUID accountId, @RequestParam(required = false) Attention attention,
      @RequestParam(required = false) Integer page) {
    PageQuery query = PageQuery.of(page, PageQuery.ADMIN_SIZE);
    Map<String, Object> params = new HashMap<>();
    StringBuilder where = new StringBuilder(" where true");
    String search = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
    if (!search.isEmpty()) {
      String digits = search.replaceAll("\\D", "");
      if (digits.length() > 10) {
        digits = digits.substring(digits.length() - 10); // +91 98765 43210 finds the stored +919876543210
      }
      where.append(" ").append("""
          and (lower(o.order_number) like :like escape '\\'
                or lower(coalesce(a.name, '')) like :like escape '\\' or lower(o.ship_name) like :like escape '\\'
                or (:digits <> '' and (o.ship_phone like :phoneLike escape '\\'
                                       or coalesce(a.phone, '') like :phoneLike escape '\\')))""");
      params.put("like", likeOf(search));
      params.put("digits", digits.length() >= 3 ? digits : "");
      params.put("phoneLike", likeOf(digits));
    }
    if (status != null) {
      where.append(" and o.status = cast(:status as orders.order_status)");
      params.put("status", status.name());
    }
    if (paymentMethod != null) {
      where.append(" and o.payment_method = cast(:method as payments.payment_method)");
      params.put("method", paymentMethod.name());
    }
    if (source != null) {
      where.append(" and o.source = cast(:source as orders.order_source)");
      params.put("source", source.name());
    }
    if (accountId != null) {
      where.append(" and o.account_id = :accountId");
      params.put("accountId", accountId);
    }
    if (attention != null) {
      where.append(" and ").append(CONDITIONS.get(attention));
    }
    String from = " from orders.customer_order o join customer.account a on a.id = o.account_id";
    long total = jdbcClient.sql("select count(*)" + from + where).params(params).query(Long.class).single();
    params.put("due", due());
    params.put("limit", query.size());
    params.put("offset", query.offset());
    List<AdminOrderRow> rows = jdbcClient.sql("""
            select o.order_number, o.created_at, o.status, o.payment_method, o.source, o.total_paise, i.pieces, i.first_name,
                   coalesce(a.name, o.ship_name) as customer_name, o.ship_phone, o.ship_city %s
            %s
            join lateral (select sum(quantity) as pieces, (array_agg(product_name order by id))[1] as first_name
                          from orders.order_item where order_id = o.id) i on true
            %s order by o.id desc limit :limit offset :offset""".formatted(FLAGS, from, where))
        .params(params)
        .query((rs, n) -> new AdminOrderRow(rs.getString("order_number"), rs.getTimestamp("created_at").toInstant(),
            OrderStatus.valueOf(rs.getString("status")), PaymentMethod.valueOf(rs.getString("payment_method")),
            OrderSource.valueOf(rs.getString("source")), rs.getLong("total_paise"), rs.getInt("pieces"),
            rs.getString("first_name"), rs.getString("customer_name"), rs.getString("ship_phone"),
            rs.getString("ship_city"), attention(rs), rs.getBoolean("highlighted")))
        .list();
    return Page.of(rows, query, total);
  }

  @GetMapping("/orders/attention")
  @Operation(summary = "How many orders need each kind of attention")
  @Transactional(readOnly = true)
  public Map<Attention, Long> attentionCounts() {
    StringBuilder sql = new StringBuilder("select ");
    CONDITIONS.forEach((a, condition) -> sql.append("count(*) filter (where ").append(condition).append(") as ")
        .append(a.name().toLowerCase(Locale.ROOT)).append(", "));
    sql.setLength(sql.length() - 2);
    sql.append(" from orders.customer_order o");
    return jdbcClient.sql(sql.toString()).query((rs, n) -> {
      Map<Attention, Long> counts = new LinkedHashMap<>();
      for (Attention a : Attention.values()) {
        counts.put(a, rs.getLong(a.name().toLowerCase(Locale.ROOT)));
      }
      return counts;
    }).single();
  }

  // One order

  @GetMapping("/orders/{n}")
  @Operation(summary = "One order with everything that happened to it, and what the admin can do next")
  @Transactional(readOnly = true)
  public AdminOrder order(@PathVariable String n) {
    UUID id = adminOrdersApi.idOf(n);
    record Head(AdminOrder order, UUID paymentId) {}
    Head head = jdbcClient.sql("""
            select o.*, a.name as account_name, a.phone as account_phone, a.contact_email %s
            from orders.customer_order o join customer.account a on a.id = o.account_id where o.id = :id"""
            .formatted(FLAGS))
        .param("id", id).param("due", due())
        .query((rs, i) -> new Head(new AdminOrder(rs.getString("order_number"), instant(rs, "created_at"),
            OrderStatus.valueOf(rs.getString("status")), OrderSource.valueOf(rs.getString("source")),
            PaymentMethod.valueOf(rs.getString("payment_method")),
            new AdminOrderCustomer(rs.getObject("account_id", UUID.class), rs.getString("account_name"),
                rs.getString("account_phone"), rs.getString("contact_email")),
            new AdminOrderAddress(rs.getString("ship_name"), rs.getString("ship_phone"), rs.getString("ship_line1"),
                rs.getString("ship_line2"), rs.getString("ship_landmark"), rs.getString("ship_city"),
                IndianState.valueOf(rs.getString("ship_state")), rs.getString("ship_pin_code")),
            List.of(), rs.getLong("items_total_paise"), rs.getLong("discount_paise"), rs.getString("discount_reason"),
            rs.getLong("delivery_charge_paise"), rs.getLong("total_paise"), instant(rs, "expires_at"),
            rs.getString("cancel_reason") == null ? null : CancelReason.valueOf(rs.getString("cancel_reason")),
            rs.getObject("delivered_on", LocalDate.class), instant(rs, "not_delivered_at"), rs.getBoolean("restocked"),
            rs.getString("campaign_source"), returnPolicy(rs), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(),
            attention(rs), rs.getBoolean("highlighted"), List.of(), null), rs.getObject("payment_id", UUID.class)))
        .optional().orElseThrow(ApiException::notFound);
    AdminOrder o = head.order();
    return new AdminOrder(o.orderNumber(), o.placedAt(), o.status(), o.source(), o.paymentMethod(), o.customer(),
        o.address(), items(id), o.itemsTotalPaise(), o.discountPaise(), o.discountReason(), o.deliveryChargePaise(),
        o.totalPaise(), o.expiresAt(), o.cancelReason(), o.deliveredOn(), o.notDeliveredAt(), o.restocked(),
        o.campaignSource(), o.returnPolicy(), payments(id, head.paymentId()), shipments(id), refunds(id), returnsApi.returns(id),
        messages(id), history(id), o.attention(), o.highlighted(), adminOrdersApi.allowedActions(id),
        adminOrdersApi.suggestedRefundPaise(id));
  }

  private List<AdminOrderItem> items(UUID orderId) {
    return jdbcClient.sql("select * from orders.order_item where order_id = :id order by id").param("id", orderId)
        .query((rs, i) -> new AdminOrderItem(rs.getObject("id", UUID.class), rs.getObject("variant_id", UUID.class),
            rs.getString("product_name"), rs.getString("size"), rs.getString("colour"), rs.getString("sku"),
            rs.getLong("mrp_paise"), rs.getLong("unit_price_paise"), rs.getInt("quantity"))).list();
  }

  private List<AdminPayment> payments(UUID orderId, UUID countingId) {
    return jdbcClient.sql("select * from payments.payment where order_id = :id order by id").param("id", orderId)
        .query((rs, i) -> new AdminPayment(rs.getObject("id", UUID.class),
            PaymentMethod.valueOf(rs.getString("method")), PaymentStatus.valueOf(rs.getString("status")),
            rs.getLong("amount_paise"), rs.getLong("refunded_paise"), rs.getObject("id", UUID.class).equals(countingId),
            rs.getString("reference"), instant(rs, "paid_at"), instant(rs, "received_at"), instant(rs, "created_at"),
            "COD".equals(rs.getString("method")) && "COLLECTED".equals(rs.getString("status"))
                ? List.of(PaymentAction.received) : List.of()))
        .list();
  }

  private List<AdminShipment> shipments(UUID orderId) {
    return jdbcClient.sql("select * from delivery.shipment where order_id = :id order by id desc").param("id", orderId)
        .query((rs, i) -> new AdminShipment(rs.getObject("id", UUID.class),
            ShipmentStatus.valueOf(rs.getString("status")), rs.getString("courier_name"), rs.getString("tracking_number"),
            rs.getString("tracking_url"), instant(rs, "picked_up_at"), rs.getObject("delivered_on", LocalDate.class),
            instant(rs, "created_at")))
        .list();
  }

  /** A failed refund can be tried again through the provider, or sent by hand; a manual one waits for the transfer. */
  private List<AdminRefund> refunds(UUID orderId) {
    return jdbcClient.sql("""
            select r.*, coalesce(a.name, a.contact_email) as approved_by_name from payments.refund r
            left join identity.app_user u on u.id = r.approved_by left join customer.account a on a.id = u.account_id
            where r.order_id = :id order by r.id""")
        .param("id", orderId)
        .query((rs, i) -> {
          RefundMethod method = RefundMethod.valueOf(rs.getString("method"));
          RefundStatus status = RefundStatus.valueOf(rs.getString("status"));
          List<RefundAction> actions = new ArrayList<>();
          if (status == RefundStatus.FAILED && method == RefundMethod.PROVIDER) {
            actions.add(RefundAction.retry);
          }
          if (status == RefundStatus.FAILED || (method == RefundMethod.MANUAL && status == RefundStatus.REQUESTED)) {
            actions.add(RefundAction.sent);
          }
          return new AdminRefund(rs.getObject("id", UUID.class), rs.getLong("amount_paise"),
              RefundReason.valueOf(rs.getString("reason")), method, status, rs.getInt("attempts"),
              rs.getString("transfer_reference"), rs.getString("failure_reason"), rs.getString("approved_by_name"),
              instant(rs, "sent_at"), instant(rs, "created_at"), actions);
        })
        .list();
  }

  private List<AdminMessage> messages(UUID orderId) {
    return jdbcClient.sql("""
            select m.*, cast(n.type as text) as notification_type from notification.message_delivery m
            join notification.notification n on n.id = m.notification_id where n.order_id = :id order by m.id""")
        .param("id", orderId)
        .query((rs, i) -> new AdminMessage(rs.getObject("id", UUID.class), rs.getString("notification_type"),
            rs.getString("recipient"), MessageStatus.valueOf(rs.getString("status")), rs.getInt("attempts"),
            rs.getString("last_error"), instant(rs, "sent_at"), instant(rs, "created_at")))
        .list();
  }

  private List<AdminOrderHistoryEntry> history(UUID orderId) {
    return jdbcClient.sql("""
            select h.created_at, cast(h.old_status as text) as old_status, cast(h.new_status as text) as new_status, h.note,
                   cast(h.actor_type as text) as actor_type,
                   case when h.actor_type = 'SYSTEM' then 'System'
                        else coalesce(actor.name, actor.contact_email, initcap(cast(h.actor_type as text))) end as actor_name
            from orders.order_history h
            left join identity.app_user u on u.id = h.actor_id
            left join customer.account actor on actor.id = u.account_id
            where h.order_id = :id order by h.id""")
        .param("id", orderId)
        .query((rs, i) -> new AdminOrderHistoryEntry(instant(rs, "created_at"),
            rs.getString("old_status") == null ? null : OrderStatus.valueOf(rs.getString("old_status")),
            OrderStatus.valueOf(rs.getString("new_status")), rs.getString("note"),
            ActorType.valueOf(rs.getString("actor_type")), rs.getString("actor_name")))
        .list();
  }

  // Actions; each answers the order as it is afterwards

  @PostMapping("/orders/{n}/confirm")
  @Operation(summary = "Confirm a cash order")
  public AdminOrder confirm(@PathVariable String n) {
    adminOrdersApi.confirm(n, actor());
    return order(n);
  }

  @PostMapping("/orders/{n}/pack")
  @Operation(summary = "The items are packed and leave the shelf")
  public AdminOrder pack(@PathVariable String n) {
    adminOrdersApi.pack(n, actor());
    return order(n);
  }

  @PostMapping("/orders/{n}/cancel")
  @Operation(summary = "Cancel with a note; a packed order's items go back to stock, and what was paid is refunded")
  public AdminOrder cancel(@PathVariable String n, @RequestBody OrderNoteForm form) {
    adminOrdersApi.cancel(n, form.note(), actor());
    return order(n);
  }

  @PostMapping("/orders/{n}/book")
  @Operation(summary = "Book the parcel with a courier, or change the booking")
  public AdminOrder book(@PathVariable String n, @RequestBody BookForm form) {
    adminOrdersApi.book(n, form.courierName(), form.trackingNumber(), form.trackingUrl(), actor());
    return order(n);
  }

  @PostMapping("/orders/{n}/ship")
  @Operation(summary = "The courier picked up the booked parcel")
  public AdminOrder ship(@PathVariable String n, @RequestBody ShipForm form) {
    adminOrdersApi.ship(n, form.pickedUpAt(), actor());
    return order(n);
  }

  @PostMapping("/orders/{n}/attempt-failed")
  @Operation(summary = "The courier could not deliver this time and tries again")
  public AdminOrder attemptFailed(@PathVariable String n, @RequestBody OrderNoteForm form) {
    adminOrdersApi.attemptFailed(n, form.note(), actor());
    return order(n);
  }

  @PostMapping("/orders/{n}/deliver")
  @Operation(summary = "Delivered on a day from the pickup to today; cash on delivery counts as collected")
  public AdminOrder deliver(@PathVariable String n, @RequestBody DeliverForm form) {
    adminOrdersApi.deliver(n, form.deliveredOn(), actor());
    return order(n);
  }

  @PostMapping("/orders/{n}/not-delivered")
  @Operation(summary = "The parcel came back or was lost")
  public AdminOrder notDelivered(@PathVariable String n, @RequestBody NotDeliveredForm form) {
    adminOrdersApi.notDelivered(n, form.outcome(), form.note(), actor());
    return order(n);
  }

  @PostMapping("/orders/{n}/restock")
  @Operation(summary = "Once, for a parcel that came back: the items that can be sold again go back to stock")
  public AdminOrder restock(@PathVariable String n, @RequestBody List<RestockLine> lines) {
    adminOrdersApi.restock(n, lines, actor());
    return order(n);
  }

  @PostMapping("/orders/{n}/resend")
  @Operation(summary = "Send the returned parcel again, or pack a replacement")
  public AdminOrder resend(@PathVariable String n, @RequestBody ResendForm form) {
    adminOrdersApi.resend(n, form.replacement(), actor());
    return order(n);
  }

  @PostMapping("/orders/{n}/correct")
  @Operation(summary = "Take back a step entered by mistake, or change the delivery date, with a reason")
  public AdminOrder correct(@PathVariable String n, @RequestBody CorrectForm form) {
    adminOrdersApi.correct(n, form.toStatus(), form.deliveredOn(), form.reason(), actor());
    return order(n);
  }

  @PostMapping("/orders/{n}/notes")
  @Operation(summary = "Add a note to the history")
  public AdminOrder addNote(@PathVariable String n, @RequestBody OrderNoteForm form) {
    adminOrdersApi.addNote(n, form.note(), actor());
    return order(n);
  }

  // Orders entered by an admin

  @PostMapping("/orders/quote")
  @Operation(summary = "What a WhatsApp, phone or other order would cost, with what stands in its way")
  public OutsideOrderQuote quote(@RequestBody OutsideQuoteForm form) {
    return outsideOrdersApi.quote(form.items(), form.pinCode(), form.paymentMethod(),
        form.discountPaise() == null ? 0 : form.discountPaise());
  }

  @PostMapping("/orders")
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(summary = "Enter an order that came by WhatsApp, phone or another way; repeating the same key gives the same order")
  public AdminOrder placeOutside(@RequestHeader(IdempotencyKey.HEADER) String key, @RequestBody OutsideOrderForm form) {
    TypedAddress a = form.address();
    DeliveryAddress address = a == null ? null
        : new DeliveryAddress(a.recipientName(), a.phone(), a.line1(), a.line2(), a.landmark(), a.city(), a.state(), a.pinCode());
    String number = outsideOrdersApi.place(IdempotencyKey.parse(key), new OutsideOrdersApi.Request(form.accountId(),
        form.newCustomer(), form.source(), form.items(), address, form.paymentMethod(), form.paymentReference(),
        form.discountPaise() == null ? 0 : form.discountPaise(), form.discountReason(), form.expectedTotalPaise(),
        form.overrideLimits()), actor());
    return order(number);
  }

  // Money and returns

  @PostMapping("/orders/{n}/refund")
  @Operation(summary = "Refund a paid order that was not delivered; needs a recent login")
  public AdminOrder refund(@PathVariable String n, @RequestBody RefundForm form) {
    adminOrdersApi.refund(n, form.amountPaise(), recentActor());
    return order(n);
  }

  @PostMapping("/orders/{n}/returns")
  @Operation(summary = "Record a return of a delivered order; the key becomes the return's ID")
  public AdminOrder recordReturn(
      @PathVariable String n, @RequestHeader(IdempotencyKey.HEADER) String key, @RequestBody ReturnForm form) {
    returnsApi.record(n, IdempotencyKey.parse(key), form.reason(), form.description(), form.reportedOn(), form.items(),
        actor());
    return order(n);
  }

  @PostMapping("/returns/{id}/approve")
  @Operation(summary = "Approve a recorded return")
  public AdminOrder approveReturn(@PathVariable UUID id) {
    return order(returnsApi.approve(id, actor()));
  }

  @PostMapping("/returns/{id}/receive")
  @Operation(summary = "The returned items have arrived")
  public AdminOrder receiveReturn(@PathVariable UUID id) {
    return order(returnsApi.receive(id, actor()));
  }

  @PostMapping("/returns/{id}/reject")
  @Operation(summary = "Reject a return with a reason")
  public AdminOrder rejectReturn(@PathVariable UUID id, @RequestBody RejectForm form) {
    return order(returnsApi.reject(id, form.reason(), actor()));
  }

  @PostMapping("/returns/{id}/accept")
  @Operation(summary = "Accept a received return and refund it; needs a recent login")
  public AdminOrder acceptReturn(@PathVariable UUID id, @RequestBody AcceptForm form) {
    return order(returnsApi.accept(id, form.refundPaise(), recentActor()));
  }

  @PostMapping("/payments/{id}/received")
  @Operation(summary = "The courier paid the cash it collected")
  public AdminOrder courierPaid(@PathVariable UUID id, @RequestBody ReferenceForm form) {
    String n = numberOf("select order_number from payments.payment where id = :id", id);
    adminOrdersApi.courierPaid(n, id, form.reference(), actor());
    return order(n);
  }

  @PostMapping("/refunds/{id}/retry")
  @Operation(summary = "Send a failed refund through the payment provider again; needs a recent login")
  public AdminOrder retryRefund(@PathVariable UUID id) {
    UUID actor = recentActor();
    String n = numberOf(REFUND_ORDER, id);
    adminOrdersApi.retryRefund(n, id, actor);
    return order(n);
  }

  @PostMapping("/refunds/{id}/sent")
  @Operation(summary = "The refund was transferred by hand; needs a recent login")
  public AdminOrder refundSent(@PathVariable UUID id, @RequestBody TransferForm form) {
    UUID actor = recentActor();
    String n = numberOf(REFUND_ORDER, id);
    adminOrdersApi.refundSent(n, id, form.transferReference(), actor);
    return order(n);
  }

  private static final String REFUND_ORDER =
      "select o.order_number from payments.refund r join orders.customer_order o on o.id = r.order_id where r.id = :id";

  private String numberOf(String sql, UUID id) {
    return jdbcClient.sql(sql).param("id", id).query(String.class).optional().orElseThrow(ApiException::notFound);
  }

  private UUID recentActor() {
    return currentUser.requireRecentLogin().userId();
  }

  private static UUID actor() {
    return CurrentUser.require().userId();
  }

  private java.time.OffsetDateTime due() {
    return clock.instant().minus(REFUND_DECISION_DUE).atOffset(ZoneOffset.UTC);
  }

  private static List<Attention> attention(ResultSet rs) throws SQLException {
    List<Attention> list = new ArrayList<>();
    for (Attention a : Attention.values()) {
      if (rs.getBoolean(a.name().toLowerCase(Locale.ROOT))) {
        list.add(a);
      }
    }
    return list;
  }

  /** The policy the order was bought under; returns follow it, whatever the shop's policy is now. */
  private static ReturnPolicy returnPolicy(ResultSet rs) throws SQLException {
    String reasons = rs.getString("return_reasons").replaceAll("[{}]", "");
    return new ReturnPolicy(rs.getBoolean("returns_accepted"), rs.getInt("return_days"),
        reasons.isEmpty() ? List.of() : java.util.Arrays.stream(reasons.split(",")).map(ReturnReason::valueOf).toList(),
        rs.getString("return_policy_text"));
  }

  private static Instant instant(ResultSet rs, String column) throws SQLException {
    Timestamp t = rs.getTimestamp(column);
    return t == null ? null : t.toInstant();
  }

  private static String likeOf(String text) {
    return "%" + text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
  }
}
