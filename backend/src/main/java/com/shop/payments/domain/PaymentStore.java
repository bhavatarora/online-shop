package com.shop.payments.domain;

import com.shop.payments.Payment;
import com.shop.payments.PaymentMethod;
import com.shop.payments.PaymentProvider;
import com.shop.payments.PaymentStatus;
import com.shop.payments.Refund;
import com.shop.payments.RefundMethod;
import com.shop.payments.RefundReason;
import com.shop.payments.RefundStatus;
import com.shop.shared.ApiException;
import com.shop.shared.Ids;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Reading, and the history that goes with every change of a status. */
@Component
class PaymentStore {

  private final JdbcClient jdbcClient;

  PaymentStore(JdbcClient jdbcClient) {
    this.jdbcClient = jdbcClient;
  }

  Payment payment(UUID id) {
    return jdbcClient.sql("select * from payments.payment where id = :id").param("id", id)
        .query(PaymentStore::payment).optional().orElseThrow(ApiException::notFound);
  }

  Payment lockPayment(UUID id) {
    return jdbcClient.sql("select * from payments.payment where id = :id for update").param("id", id)
        .query(PaymentStore::payment).optional().orElseThrow(ApiException::notFound);
  }

  Optional<Payment> byProviderRef(PaymentProvider provider, String providerOrderRef) {
    return jdbcClient.sql("""
            select * from payments.payment
            where provider = cast(:provider as payments.payment_provider) and provider_order_ref = :ref""")
        .param("provider", provider.name()).param("ref", providerOrderRef).query(PaymentStore::payment).optional();
  }

  List<Payment> payments(UUID orderId) {
    return jdbcClient.sql("select * from payments.payment where order_id = :orderId order by id")
        .param("orderId", orderId).query(PaymentStore::payment).list();
  }

  List<Refund> refunds(UUID orderId) {
    return jdbcClient.sql("select * from payments.refund where order_id = :orderId order by id")
        .param("orderId", orderId).query(PaymentStore::refund).list();
  }

  Refund lockRefund(UUID id) {
    return jdbcClient.sql("select * from payments.refund where id = :id for update").param("id", id)
        .query(PaymentStore::refund).optional().orElseThrow(ApiException::notFound);
  }

  boolean refundExists(UUID id) {
    return id != null && jdbcClient.sql("select exists (select 1 from payments.refund where id = :id)").param("id", id)
        .query(Boolean.class).single();
  }

  Optional<Refund> refundByKey(String requestKey) {
    return jdbcClient.sql("select * from payments.refund where request_key = :key").param("key", requestKey)
        .query(PaymentStore::refund).optional();
  }

  void addPaymentHistory(UUID paymentId, PaymentStatus from, PaymentStatus to, String note, UUID actorId) {
    jdbcClient.sql("""
            insert into payments.payment_history (id, payment_id, old_status, new_status, note, actor_id)
            values (:id, :paymentId, cast(:from as payments.payment_status), cast(:to as payments.payment_status),
                    cast(:note as varchar), cast(:actorId as uuid))""")
        .param("id", Ids.newId()).param("paymentId", paymentId).param("from", from == null ? null : from.name())
        .param("to", to.name()).param("note", note).param("actorId", text(actorId)).update();
  }

  void addRefundHistory(UUID refundId, RefundStatus from, RefundStatus to, String note, UUID actorId) {
    jdbcClient.sql("""
            insert into payments.refund_history (id, refund_id, old_status, new_status, note, actor_id)
            values (:id, :refundId, cast(:from as payments.refund_status), cast(:to as payments.refund_status),
                    cast(:note as varchar), cast(:actorId as uuid))""")
        .param("id", Ids.newId()).param("refundId", refundId).param("from", from == null ? null : from.name())
        .param("to", to.name()).param("note", shortened(note, 200)).param("actorId", text(actorId)).update();
  }

  static String text(UUID id) {
    return id == null ? null : id.toString();
  }

  static String shortened(String text, int max) {
    return text == null || text.length() <= max ? text : text.substring(0, max);
  }

  private static Instant instant(ResultSet rs, String column) throws SQLException {
    Timestamp t = rs.getTimestamp(column);
    return t == null ? null : t.toInstant();
  }

  private static Payment payment(ResultSet rs, int row) throws SQLException {
    String provider = rs.getString("provider");
    return new Payment(rs.getObject("id", UUID.class), rs.getObject("order_id", UUID.class),
        rs.getObject("account_id", UUID.class), rs.getString("order_number"), PaymentMethod.valueOf(rs.getString("method")),
        PaymentStatus.valueOf(rs.getString("status")), rs.getLong("amount_paise"), rs.getLong("refunded_paise"),
        provider == null ? null : PaymentProvider.valueOf(provider), rs.getString("provider_order_ref"),
        rs.getString("provider_payment_ref"), rs.getString("checkout_url"), rs.getString("reference"),
        instant(rs, "paid_at"), instant(rs, "received_at"), instant(rs, "created_at"));
  }

  static Refund refund(ResultSet rs, int row) throws SQLException {
    return new Refund(rs.getObject("id", UUID.class), rs.getObject("payment_id", UUID.class),
        rs.getObject("order_id", UUID.class), rs.getObject("account_id", UUID.class), rs.getLong("amount_paise"),
        RefundReason.valueOf(rs.getString("reason")), RefundMethod.valueOf(rs.getString("method")),
        RefundStatus.valueOf(rs.getString("status")), rs.getString("provider_refund_ref"),
        rs.getString("transfer_reference"), rs.getObject("approved_by", UUID.class), rs.getInt("attempts"),
        rs.getString("failure_reason"), instant(rs, "sent_at"));
  }
}
