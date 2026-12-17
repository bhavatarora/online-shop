package com.shop.orders.domain;

import com.shop.orders.ActorType;
import com.shop.orders.OrderStatus;
import com.shop.orders.ReturnReason;
import com.shop.orders.ReturnStatus;
import com.shop.orders.ReturnsApi;
import com.shop.orders.domain.OrderData.Item;
import com.shop.payments.PaymentsApi;
import com.shop.payments.PaymentsApi.RefundRequest;
import com.shop.payments.RefundReason;
import com.shop.shared.AccountLock;
import com.shop.shared.ApiError.FieldError;
import com.shop.shared.ApiException;
import com.shop.shared.ErrorCode;
import com.shop.shared.IdempotencyKey;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Every change takes the account lock, then the order row, then the return row, like the other order changes, so the
 * quantities of two returns of one order are counted one after the other.
 */
@Service
class ReturnService implements ReturnsApi {

  private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");

  private final OrderStore orderStore;
  private final PaymentsApi paymentsApi;
  private final AccountLock accountLock;
  private final JdbcClient jdbcClient;
  private final Clock clock;

  ReturnService(OrderStore orderStore, PaymentsApi paymentsApi, AccountLock accountLock, JdbcClient jdbcClient, Clock clock) {
    this.orderStore = orderStore;
    this.paymentsApi = paymentsApi;
    this.accountLock = accountLock;
    this.jdbcClient = jdbcClient;
    this.clock = clock;
  }

  private record Case(UUID id, UUID orderId, ReturnStatus status, ReturnReason reason, String description,
      LocalDate reportedOn, String rejectionReason) {}

  /** What makes a repeated key the same request: the order and the items. */
  private record SameRequest(UUID orderId, Set<ReturnLine> items) {}

  @Override
  @Transactional(readOnly = true)
  public List<ReturnView> returns(UUID orderId) {
    OrderData order = orderStore.find(orderId).orElseThrow(ApiException::notFound);
    List<ReturnView> views = new ArrayList<>();
    for (Case c : cases(orderId)) {
      List<ReturnLine> lines = lines(c.id());
      views.add(new ReturnView(c.id(), c.status(), c.reason(), c.description(), c.reportedOn(), c.rejectionReason(), lines,
          suggestedRefund(order, c.id(), lines), actions(c.status())));
    }
    return views;
  }

  private static List<ReturnAction> actions(ReturnStatus status) {
    return switch (status) {
      case RECORDED -> List.of(ReturnAction.approve, ReturnAction.reject);
      case APPROVED -> List.of(ReturnAction.receive, ReturnAction.reject);
      case RECEIVED -> List.of(ReturnAction.accept, ReturnAction.reject);
      case ACCEPTED, REJECTED -> List.of();
    };
  }

  @Override
  @Transactional(readOnly = true)
  public boolean canRecord(UUID orderId) {
    OrderData o = orderStore.find(orderId).orElseThrow(ApiException::notFound);
    if (o.status() != OrderStatus.DELIVERED || !o.returnPolicy().accepted() || o.returnPolicy().reasons().isEmpty()) {
      return false;
    }
    Map<UUID, Integer> returned = returnedSoFar(orderId, null);
    return orderStore.items(orderId).stream().anyMatch(i -> returned.getOrDefault(i.id(), 0) < i.quantity());
  }

  @Override
  @Transactional
  public String record(
      String number, UUID key, ReturnReason reason, String description, LocalDate reportedOn, List<ReturnLine> items,
      UUID actorId) {
    UUID orderId = orderStore.idOf(number).orElseThrow(ApiException::notFound);
    OrderData o = lockOrder(orderId);
    Set<ReturnLine> asked = items == null ? Set.of() : new HashSet<>(items);
    Optional<Case> before = find(key);
    if (before.isPresent()) {
      IdempotencyKey.requireSameRequest(new SameRequest(before.get().orderId(), new HashSet<>(lines(key))),
          new SameRequest(orderId, asked));
      return number;
    }
    if (o.status() != OrderStatus.DELIVERED || !o.returnPolicy().accepted()) {
      throw new ApiException(ErrorCode.RETURN_NOT_ALLOWED, "Returns are possible only after delivery, under the order's policy");
    }
    List<FieldError> errors = new ArrayList<>();
    if (reason == null) {
      errors.add(new FieldError("reason", "Choose the reason"));
    } else if (!o.returnPolicy().reasons().contains(reason)) {
      throw new ApiException(ErrorCode.RETURN_NOT_ALLOWED, "The order's policy does not accept this reason");
    }
    String text = description == null || description.isBlank() ? null : description.trim();
    if (text != null && text.length() > 500) {
      errors.add(new FieldError("description", "At most 500 characters"));
    }
    LocalDate today = LocalDate.now(clock.withZone(INDIA));
    LocalDate last = o.deliveredOn().plusDays(o.returnPolicy().days());
    if (reportedOn == null || reportedOn.isBefore(o.deliveredOn()) || reportedOn.isAfter(today)) {
      errors.add(new FieldError("reportedOn", "From the delivery day to today"));
    } else if (reportedOn.isAfter(last)) {
      throw new ApiException(ErrorCode.RETURN_NOT_ALLOWED, "Reported after the last day for returns, " + last);
    }
    errors.addAll(checkQuantities(o, items));
    if (!errors.isEmpty()) {
      throw ApiException.validation(errors);
    }

    jdbcClient.sql("""
            insert into orders.return_case (id, order_id, account_id, status, reason, description, reported_on, created_by)
            values (:id, :orderId, :accountId, 'RECORDED', cast(:reason as orders.return_reason), cast(:description as varchar),
              :reportedOn, :createdBy)""")
        .param("id", key).param("orderId", orderId).param("accountId", o.accountId()).param("reason", reason.name())
        .param("description", text).param("reportedOn", reportedOn).param("createdBy", actorId).update();
    for (ReturnLine line : items) {
      jdbcClient.sql("""
              insert into orders.return_item (return_id, order_item_id, order_id, quantity)
              values (:returnId, :itemId, :orderId, :quantity)""")
          .param("returnId", key).param("itemId", line.orderItemId()).param("orderId", orderId)
          .param("quantity", line.quantity()).update();
    }
    addHistory(key, null, ReturnStatus.RECORDED, text, actorId);
    int pieces = items.stream().mapToInt(ReturnLine::quantity).sum();
    note(o, "Return recorded: " + pieces + (pieces == 1 ? " item" : " items") + ", " + reasonText(reason), actorId);
    return number;
  }

  /** Each item of this order at most once, and with other returns that were not rejected, no more than was bought. */
  private List<FieldError> checkQuantities(OrderData o, List<ReturnLine> lines) {
    List<FieldError> errors = new ArrayList<>();
    if (lines == null || lines.isEmpty()) {
      errors.add(new FieldError("items", "Choose at least one item"));
      return errors;
    }
    Map<UUID, Item> items = orderStore.items(o.id()).stream().collect(Collectors.toMap(Item::id, Function.identity()));
    Map<UUID, Integer> returned = returnedSoFar(o.id(), null);
    Set<UUID> seen = new HashSet<>();
    for (int i = 0; i < lines.size(); i++) {
      ReturnLine line = lines.get(i);
      Item item = line.orderItemId() == null ? null : items.get(line.orderItemId());
      if (item == null || !seen.add(line.orderItemId())) {
        errors.add(new FieldError("items[" + i + "].orderItemId", "Not an item of this order"));
        continue;
      }
      int left = item.quantity() - returned.getOrDefault(item.id(), 0);
      if (line.quantity() < 1 || line.quantity() > left) {
        errors.add(new FieldError("items[" + i + "].quantity",
            left == 0 ? "Everything of this item has been returned already" : "From 1 to " + left));
      }
    }
    return errors;
  }

  @Override
  @Transactional
  public String approve(UUID returnId, UUID actorId) {
    return change(returnId, ReturnStatus.RECORDED, ReturnStatus.APPROVED, null, actorId, "Return approved");
  }

  @Override
  @Transactional
  public String receive(UUID returnId, UUID actorId) {
    return change(returnId, ReturnStatus.APPROVED, ReturnStatus.RECEIVED, null, actorId, "Returned items received");
  }

  @Override
  @Transactional
  public String reject(UUID returnId, String reason, UUID actorId) {
    String text = reason == null ? "" : reason.trim();
    if (text.isEmpty() || text.length() > 300) {
      throw ApiException.validation(List.of(new FieldError("reason", text.isEmpty() ? "Enter why" : "At most 300 characters")));
    }
    Case c = lockCase(returnId);
    if (c.status() == ReturnStatus.ACCEPTED || c.status() == ReturnStatus.REJECTED) {
      throw new ApiException(ErrorCode.STATUS_CHANGED);
    }
    jdbcClient.sql("""
            update orders.return_case set status = 'REJECTED', rejection_reason = :reason, updated_at = now()
            where id = :id and status = cast(:from as orders.return_status)""")
        .param("reason", text).param("id", returnId).param("from", c.status().name()).update();
    addHistory(returnId, c.status(), ReturnStatus.REJECTED, text, actorId);
    OrderData o = orderStore.find(c.orderId()).orElseThrow();
    note(o, "Return rejected: " + text, actorId);
    return o.number();
  }

  @Override
  @Transactional
  public String accept(UUID returnId, long refundPaise, UUID actorId) {
    if (refundPaise < 1) {
      throw ApiException.validation(List.of(new FieldError("refundPaise", "Enter the amount to refund")));
    }
    Case c = lockCase(returnId);
    OrderData o = orderStore.find(c.orderId()).orElseThrow();
    if (c.status() != ReturnStatus.RECEIVED || o.paymentId() == null) {
      throw new ApiException(ErrorCode.STATUS_CHANGED);
    }
    paymentsApi.refund(new RefundRequest(o.paymentId(), refundPaise, RefundReason.RETURN, "return:" + returnId, returnId,
        actorId));
    return change(returnId, ReturnStatus.RECEIVED, ReturnStatus.ACCEPTED, null, actorId,
        "Return accepted; " + rupees(refundPaise) + " to be refunded");
  }

  private String change(UUID returnId, ReturnStatus from, ReturnStatus to, String note, UUID actorId, String orderNote) {
    Case c = lockCase(returnId);
    int changed = jdbcClient.sql("""
            update orders.return_case set status = cast(:to as orders.return_status), updated_at = now()
            where id = :id and status = cast(:from as orders.return_status)""")
        .param("to", to.name()).param("id", returnId).param("from", from.name()).update();
    if (changed == 0) {
      throw new ApiException(ErrorCode.STATUS_CHANGED);
    }
    addHistory(returnId, c.status(), to, note, actorId);
    OrderData o = orderStore.find(c.orderId()).orElseThrow();
    note(o, orderNote, actorId);
    return o.number();
  }

  /**
   * Item prices minus their share of the order's discount, rounded down to a rupee, plus the delivery charge once
   * everything of the order is being returned; never more than is left of the payment.
   */
  private long suggestedRefund(OrderData o, UUID returnId, List<ReturnLine> lines) {
    Map<UUID, Item> items = orderStore.items(o.id()).stream().collect(Collectors.toMap(Item::id, Function.identity()));
    long valuePaise = lines.stream().mapToLong(l -> items.get(l.orderItemId()).unitPricePaise() * l.quantity()).sum();
    long discountSharePaise = o.itemsTotalPaise() == 0 ? 0 : Math.ceilDiv(o.discountPaise() * valuePaise, o.itemsTotalPaise());
    long suggestedPaise = Math.max(0, valuePaise - discountSharePaise) / 100 * 100;
    Map<UUID, Integer> returned = returnedSoFar(o.id(), returnId);
    lines.forEach(l -> returned.merge(l.orderItemId(), l.quantity(), Integer::sum));
    boolean everything = items.values().stream().allMatch(i -> returned.getOrDefault(i.id(), 0) >= i.quantity());
    if (everything) {
      suggestedPaise += o.deliveryChargePaise();
    }
    long leftPaise = paymentsApi.payments(o.id()).stream().filter(p -> p.id().equals(o.paymentId()))
        .mapToLong(p -> p.amountPaise() - p.refundedPaise()).findFirst().orElse(0);
    return Math.min(suggestedPaise, leftPaise);
  }

  /** Pieces per order item in returns that were not rejected, leaving out one return if given. */
  private Map<UUID, Integer> returnedSoFar(UUID orderId, UUID except) {
    Map<UUID, Integer> returned = new HashMap<>();
    jdbcClient.sql("""
            select ri.order_item_id, sum(ri.quantity) as pieces from orders.return_item ri
            join orders.return_case rc on rc.id = ri.return_id
            where rc.order_id = :orderId and rc.status <> 'REJECTED' and rc.id is distinct from :except
            group by ri.order_item_id""")
        .param("orderId", orderId).param("except", except)
        .query((rs, i) -> returned.put(rs.getObject("order_item_id", UUID.class), rs.getInt("pieces"))).list();
    return returned;
  }

  private OrderData lockOrder(UUID orderId) {
    accountLock.lock(orderStore.find(orderId).orElseThrow(ApiException::notFound).accountId());
    return orderStore.lock(orderId).orElseThrow();
  }

  private Case lockCase(UUID returnId) {
    Case c = find(returnId).orElseThrow(ApiException::notFound);
    lockOrder(c.orderId());
    return jdbcClient.sql("select * from orders.return_case where id = :id for update").param("id", returnId)
        .query(ReturnService::returnCase).single();
  }

  private Optional<Case> find(UUID returnId) {
    return jdbcClient.sql("select * from orders.return_case where id = :id").param("id", returnId)
        .query(ReturnService::returnCase).optional();
  }

  private List<Case> cases(UUID orderId) {
    return jdbcClient.sql("select * from orders.return_case where order_id = :orderId order by created_at, id").param("orderId", orderId)
        .query(ReturnService::returnCase).list();
  }

  private List<ReturnLine> lines(UUID returnId) {
    return jdbcClient.sql("select order_item_id, quantity from orders.return_item where return_id = :id order by order_item_id")
        .param("id", returnId)
        .query((rs, i) -> new ReturnLine(rs.getObject("order_item_id", UUID.class), rs.getInt("quantity"))).list();
  }

  private static Case returnCase(java.sql.ResultSet rs, int row) throws java.sql.SQLException {
    return new Case(rs.getObject("id", UUID.class), rs.getObject("order_id", UUID.class),
        ReturnStatus.valueOf(rs.getString("status")), ReturnReason.valueOf(rs.getString("reason")),
        rs.getString("description"), rs.getObject("reported_on", LocalDate.class), rs.getString("rejection_reason"));
  }

  private void addHistory(UUID returnId, ReturnStatus from, ReturnStatus to, String note, UUID actorId) {
    jdbcClient.sql("""
            insert into orders.return_history (id, return_id, old_status, new_status, note, actor_id)
            values (:id, :returnId, cast(:from as orders.return_status), cast(:to as orders.return_status),
              cast(:note as varchar), cast(:actorId as uuid))""")
        .param("id", com.shop.shared.Ids.newId()).param("returnId", returnId).param("from", from == null ? null : from.name())
        .param("to", to.name()).param("note", note).param("actorId", actorId == null ? null : actorId.toString()).update();
  }

  private void note(OrderData o, String text, UUID actorId) {
    orderStore.addHistory(o.id(), o.status(), o.status(), text, ActorType.ADMIN, actorId);
  }

  private static String reasonText(ReturnReason reason) {
    return switch (reason) {
      case DEFECTIVE -> "defective";
      case DAMAGED -> "damaged";
      case WRONG_ITEM -> "wrong item";
    };
  }

  static String rupees(long paise) {
    return paise % 100 == 0 ? "₹" + paise / 100 : "₹%d.%02d".formatted(paise / 100, paise % 100);
  }
}
