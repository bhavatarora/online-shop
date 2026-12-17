package com.shop.orders.domain;

import com.shop.customer.CustomerApi.DeliveryAddress;
import com.shop.customer.IndianState;
import com.shop.orders.ActorType;
import com.shop.orders.CancelReason;
import com.shop.orders.OrderSource;
import com.shop.orders.OrderStatus;
import com.shop.orders.ReturnPolicy;
import com.shop.orders.ReturnReason;
import com.shop.orders.domain.OrderData.Item;
import com.shop.orders.domain.OrderData.StatusChange;
import com.shop.payments.PaymentMethod;
import com.shop.shared.Ids;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
class OrderStore {

  private final JdbcClient jdbcClient;

  OrderStore(JdbcClient jdbcClient) {
    this.jdbcClient = jdbcClient;
  }

  /** The only way customers reach an order: by its number and their own account together. */
  Optional<OrderData> findOwn(String number, UUID accountId) {
    return jdbcClient.sql("select * from orders.customer_order where order_number = :number and account_id = :accountId")
        .param("number", number).param("accountId", accountId).query(OrderStore::order).optional();
  }

  Optional<OrderData> find(UUID id) {
    return jdbcClient.sql("select * from orders.customer_order where id = :id").param("id", id)
        .query(OrderStore::order).optional();
  }

  Optional<OrderData> lock(UUID id) {
    return jdbcClient.sql("select * from orders.customer_order where id = :id for update").param("id", id)
        .query(OrderStore::order).optional();
  }

  Optional<UUID> idOf(String number) {
    return jdbcClient.sql("select id from orders.customer_order where order_number = :number").param("number", number)
        .query(UUID.class).optional();
  }

  boolean restocked(UUID orderId) {
    return jdbcClient.sql("select restocked from orders.customer_order where id = :id").param("id", orderId)
        .query(Boolean.class).single();
  }

  boolean hasReturns(UUID orderId) {
    return jdbcClient.sql("select exists (select 1 from orders.return_case where order_id = :id)").param("id", orderId)
        .query(Boolean.class).single();
  }

  void setDeliveredOn(UUID orderId, LocalDate on) {
    jdbcClient.sql("update orders.customer_order set delivered_on = :on, updated_at = now() where id = :id")
        .param("on", on, java.sql.Types.DATE).param("id", orderId).update();
  }

  /** Null clears it, when the outcome was a mistake. */
  void setNotDeliveredAt(UUID orderId, Instant at) {
    jdbcClient.sql("update orders.customer_order set not_delivered_at = :at, updated_at = now() where id = :id")
        .param("at", at == null ? null : at(at), java.sql.Types.TIMESTAMP_WITH_TIMEZONE).param("id", orderId).update();
  }

  void setRestocked(UUID orderId, boolean restocked) {
    jdbcClient.sql("update orders.customer_order set restocked = :restocked, updated_at = now() where id = :id")
        .param("restocked", restocked).param("id", orderId).update();
  }

  Optional<OrderData> byCheckoutKey(UUID key) {
    return jdbcClient.sql("select * from orders.customer_order where checkout_key = :key").param("key", key)
        .query(OrderStore::order).optional();
  }

  Optional<UUID> unpaidOf(UUID accountId) {
    return jdbcClient.sql("select id from orders.customer_order where account_id = :accountId and status = 'AWAITING_PAYMENT'")
        .param("accountId", accountId).query(UUID.class).optional();
  }

  /** A website order placed after this one that has not been cancelled. */
  boolean hasNewerOrder(OrderData order) {
    return jdbcClient.sql("""
            select exists (select 1 from orders.customer_order
                           where account_id = :accountId and source = 'WEBSITE' and id > :id and status <> 'CANCELLED')""")
        .param("accountId", order.accountId()).param("id", order.id()).query(Boolean.class).single();
  }

  List<UUID> expired(Instant now) {
    return jdbcClient.sql("""
            select id from orders.customer_order
            where status in ('AWAITING_PAYMENT', 'AWAITING_CONFIRMATION') and expires_at <= :now order by expires_at""")
        .param("now", at(now)).query(UUID.class).list();
  }

  List<Item> items(UUID orderId) {
    return jdbcClient.sql("select * from orders.order_item where order_id = :orderId order by id").param("orderId", orderId)
        .query((rs, i) -> new Item(rs.getObject("id", UUID.class), rs.getObject("variant_id", UUID.class),
            rs.getString("product_name"), rs.getString("size"), rs.getString("colour"), rs.getString("sku"),
            rs.getLong("mrp_paise"), rs.getLong("unit_price_paise"), rs.getInt("quantity"))).list();
  }

  List<StatusChange> timeline(UUID orderId) {
    return jdbcClient.sql("""
            select new_status, created_at from orders.order_history
            where order_id = :orderId and old_status is distinct from new_status order by id""")
        .param("orderId", orderId)
        .query((rs, i) -> new StatusChange(OrderStatus.valueOf(rs.getString("new_status")),
            rs.getTimestamp("created_at").toInstant())).list();
  }

  /** {@code discountReason} and {@code createdBy} only for orders an admin entered. */
  void insert(OrderData o, String campaignSource, String discountReason, UUID createdBy) {
    jdbcClient.sql("""
            insert into orders.customer_order (id, order_number, account_id, source, status, payment_method,
              items_total_paise, discount_paise, delivery_charge_paise, total_paise, ship_name, ship_phone, ship_line1,
              ship_line2, ship_landmark, ship_city, ship_state, ship_pin_code, returns_accepted, return_days, return_reasons,
              return_policy_text, reservation_id, expires_at, campaign_source, checkout_key, created_at, discount_reason, created_by)
            values (:id, :number, :accountId, cast(:source as orders.order_source), cast(:status as orders.order_status),
              cast(:method as payments.payment_method), :itemsTotal, :discount, :delivery, :total, :name, :phone, :line1,
              cast(:line2 as varchar), cast(:landmark as varchar), :city, cast(:state as customer.indian_state), :pin,
              :accepted, :days, cast(:reasons as orders.return_reason[]), :policy, :reservationId,
              cast(:expiresAt as timestamptz), cast(:campaign as varchar), :key, :placedAt, cast(:discountReason as varchar),
              cast(:createdBy as uuid))""")
        .param("id", o.id()).param("number", o.number()).param("accountId", o.accountId()).param("source", o.source().name())
        .param("status", o.status().name()).param("method", o.paymentMethod().name())
        .param("itemsTotal", o.itemsTotalPaise()).param("discount", o.discountPaise())
        .param("delivery", o.deliveryChargePaise()).param("total", o.totalPaise())
        .param("name", o.address().recipientName()).param("phone", o.address().phone()).param("line1", o.address().line1())
        .param("line2", o.address().line2()).param("landmark", o.address().landmark()).param("city", o.address().city())
        .param("state", o.address().state().name()).param("pin", o.address().pinCode())
        .param("accepted", o.returnPolicy().accepted()).param("days", o.returnPolicy().days())
        .param("reasons", o.returnPolicy().reasons().stream().map(Enum::name).collect(Collectors.joining(",", "{", "}")))
        .param("policy", o.returnPolicy().text()).param("reservationId", o.reservationId())
        .param("expiresAt", o.expiresAt() == null ? null : o.expiresAt().toString()).param("campaign", campaignSource)
        .param("key", o.checkoutKey()).param("placedAt", at(o.placedAt())).param("discountReason", discountReason)
        .param("createdBy", createdBy == null ? null : createdBy.toString()).update();
  }

  void insertItem(OrderData o, Item item) {
    jdbcClient.sql("""
            insert into orders.order_item (id, order_id, account_id, variant_id, product_name, size, colour, sku, mrp_paise,
              unit_price_paise, quantity)
            values (:id, :orderId, :accountId, :variantId, :name, cast(:size as varchar), cast(:colour as varchar),
              cast(:sku as varchar), :mrp, :price, :quantity)""")
        .param("id", item.id()).param("orderId", o.id()).param("accountId", o.accountId()).param("variantId", item.variantId())
        .param("name", item.name()).param("size", item.size()).param("colour", item.colour()).param("sku", item.sku())
        .param("mrp", item.mrpPaise()).param("price", item.unitPricePaise()).param("quantity", item.quantity()).update();
  }

  void setPayment(UUID orderId, UUID paymentId) {
    jdbcClient.sql("update orders.customer_order set payment_id = :paymentId, updated_at = now() where id = :id")
        .param("paymentId", paymentId).param("id", orderId).update();
  }

  /** {@code expires_at} is only for the two waiting statuses. False if the status is no longer the expected one. */
  boolean changeStatus(OrderData o, OrderStatus to, CancelReason cancelReason) {
    return jdbcClient.sql("""
            update orders.customer_order
            set status = cast(:to as orders.order_status), cancel_reason = cast(:reason as orders.cancel_reason),
                expires_at = null, updated_at = now()
            where id = :id and status = cast(:from as orders.order_status)""")
        .param("to", to.name()).param("reason", cancelReason == null ? null : cancelReason.name()).param("id", o.id())
        .param("from", o.status().name()).update() == 1;
  }

  void setReservation(UUID orderId, UUID reservationId) {
    jdbcClient.sql("update orders.customer_order set reservation_id = :reservationId, updated_at = now() where id = :id")
        .param("reservationId", reservationId).param("id", orderId).update();
  }

  void addHistory(UUID orderId, OrderStatus from, OrderStatus to, String note, ActorType actor, UUID actorId) {
    jdbcClient.sql("""
            insert into orders.order_history (id, order_id, old_status, new_status, note, actor_type, actor_id)
            values (:id, :orderId, cast(:from as orders.order_status), cast(:to as orders.order_status),
              cast(:note as varchar), cast(:actor as orders.actor_type), cast(:actorId as uuid))""")
        .param("id", Ids.newId()).param("orderId", orderId).param("from", from == null ? null : from.name())
        .param("to", to.name()).param("note", note).param("actor", actor.name())
        .param("actorId", actorId == null ? null : actorId.toString()).update();
  }

  static OffsetDateTime at(Instant instant) {
    return instant.atOffset(ZoneOffset.UTC);
  }

  private static OrderData order(ResultSet rs, int row) throws SQLException {
    Timestamp expires = rs.getTimestamp("expires_at");
    String cancelReason = rs.getString("cancel_reason");
    // An array of a PostgreSQL enum type, read as its text {A,B}.
    String reasons = rs.getString("return_reasons").replaceAll("[{}]", "");
    return new OrderData(rs.getObject("id", UUID.class), rs.getString("order_number"),
        rs.getObject("account_id", UUID.class), OrderSource.valueOf(rs.getString("source")),
        OrderStatus.valueOf(rs.getString("status")), PaymentMethod.valueOf(rs.getString("payment_method")),
        rs.getLong("items_total_paise"), rs.getLong("discount_paise"), rs.getLong("delivery_charge_paise"),
        rs.getLong("total_paise"),
        new DeliveryAddress(rs.getString("ship_name"), rs.getString("ship_phone"), rs.getString("ship_line1"),
            rs.getString("ship_line2"), rs.getString("ship_landmark"), rs.getString("ship_city"),
            IndianState.valueOf(rs.getString("ship_state")), rs.getString("ship_pin_code")),
        new ReturnPolicy(rs.getBoolean("returns_accepted"), rs.getInt("return_days"),
            reasons.isEmpty() ? List.of() : Arrays.stream(reasons.split(",")).map(ReturnReason::valueOf).toList(),
            rs.getString("return_policy_text")),
        rs.getObject("reservation_id", UUID.class), rs.getObject("payment_id", UUID.class),
        expires == null ? null : expires.toInstant(), cancelReason == null ? null : CancelReason.valueOf(cancelReason),
        rs.getObject("delivered_on", LocalDate.class), rs.getObject("checkout_key", UUID.class),
        rs.getTimestamp("created_at").toInstant());
  }
}
