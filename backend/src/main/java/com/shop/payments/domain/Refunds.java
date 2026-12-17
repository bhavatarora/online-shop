package com.shop.payments.domain;

import com.shop.payments.Payment;
import com.shop.payments.PaymentMethod;
import com.shop.payments.PaymentStatus;
import com.shop.payments.PaymentsApi.RefundRequest;
import com.shop.payments.Refund;
import com.shop.payments.RefundMethod;
import com.shop.payments.RefundSent;
import com.shop.payments.RefundStatus;
import com.shop.payments.domain.PaymentGateway.RefundResult;
import com.shop.payments.domain.PaymentGateway.RefundState;
import com.shop.shared.ApiException;
import com.shop.shared.ErrorCode;
import com.shop.shared.IdempotencyKey;
import com.shop.shared.Ids;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Component
class Refunds {

  private static final Logger log = LoggerFactory.getLogger(Refunds.class);

  /** After the 1st, 2nd, ... failure; after one more, the refund is FAILED and an admin decides. */
  private static final List<Duration> WAITS = List.of(Duration.ofMinutes(1), Duration.ofMinutes(5),
      Duration.ofMinutes(30), Duration.ofHours(2), Duration.ofHours(12));
  private static final Duration CHECK_AGAIN = Duration.ofMinutes(1);
  /** While one copy of the application is sending a refund, the others leave it alone. */
  private static final Duration RESERVED_FOR = Duration.ofMinutes(5);

  private final PaymentStore paymentStore;
  private final ObjectProvider<PaymentGateway> paymentGateway;
  private final JdbcClient jdbcClient;
  private final TransactionTemplate transactionTemplate;
  private final ApplicationEventPublisher applicationEventPublisher;
  private final Clock clock;

  Refunds(
      PaymentStore paymentStore, ObjectProvider<PaymentGateway> paymentGateway, JdbcClient jdbcClient,
      TransactionTemplate transactionTemplate, ApplicationEventPublisher applicationEventPublisher, Clock clock) {
    this.paymentStore = paymentStore;
    this.paymentGateway = paymentGateway;
    this.jdbcClient = jdbcClient;
    this.transactionTemplate = transactionTemplate;
    this.applicationEventPublisher = applicationEventPublisher;
    this.clock = clock;
  }

  private record SameRequest(UUID paymentId, long amountPaise) {}

  UUID request(RefundRequest r) {
    Payment payment = paymentStore.lockPayment(r.paymentId());
    Optional<Refund> existing = paymentStore.refundByKey(r.requestKey());
    if (existing.isPresent()) {
      Refund e = existing.get();
      IdempotencyKey.requireSameRequest(
          new SameRequest(e.paymentId(), e.amountPaise()), new SameRequest(r.paymentId(), r.amountPaise()));
      return e.id();
    }
    boolean shopHasTheMoney = switch (payment.status()) {
      case PAID, COLLECTED, RECEIVED -> true;
      case PENDING, NOT_COMPLETED, NOT_COLLECTED -> false;
    };
    if (!shopHasTheMoney) {
      throw new ApiException(ErrorCode.STATUS_CHANGED);
    }
    if (r.amountPaise() < 1) {
      throw new IllegalArgumentException("A refund needs an amount");
    }
    int counted = jdbcClient.sql("""
            update payments.payment set refunded_paise = refunded_paise + :amount, updated_at = now()
            where id = :id and amount_paise - refunded_paise >= :amount""")
        .param("amount", r.amountPaise()).param("id", r.paymentId()).update();
    if (counted == 0) {
      throw new ApiException(ErrorCode.REFUND_TOO_HIGH);
    }
    UUID id = Ids.newId();
    boolean byProvider = payment.method() == PaymentMethod.ONLINE;
    jdbcClient.sql("""
            insert into payments.refund (id, payment_id, order_id, account_id, amount_paise, reason, method, status,
              request_key, source_id, approved_by, next_attempt_at)
            values (:id, :paymentId, :orderId, :accountId, :amount, cast(:reason as payments.refund_reason),
              cast(:method as payments.refund_method), 'REQUESTED', :key, cast(:sourceId as uuid), cast(:approvedBy as uuid),
              cast(:next as timestamptz))""")
        .param("id", id).param("paymentId", payment.id()).param("orderId", payment.orderId())
        .param("accountId", payment.accountId()).param("amount", r.amountPaise()).param("reason", r.reason().name())
        .param("method", (byProvider ? RefundMethod.PROVIDER : RefundMethod.MANUAL).name()).param("key", r.requestKey())
        .param("sourceId", PaymentStore.text(r.sourceId())).param("approvedBy", PaymentStore.text(r.approvedBy()))
        .param("next", byProvider ? clock.instant().toString() : null).update();
    paymentStore.addRefundHistory(id, null, RefundStatus.REQUESTED, null, r.approvedBy());
    return id;
  }

  void retry(UUID refundId, UUID actorId) {
    int changed = jdbcClient.sql("""
            update payments.refund
            set status = 'REQUESTED', attempts = 0, next_attempt_at = :now, failure_reason = null, updated_at = now()
            where id = :id and method = 'PROVIDER' and status = 'FAILED'""")
        .param("now", at(clock.instant())).param("id", refundId).update();
    if (changed == 0) {
      throw new ApiException(ErrorCode.STATUS_CHANGED);
    }
    paymentStore.addRefundHistory(refundId, RefundStatus.FAILED, RefundStatus.REQUESTED, "Tried again", actorId);
  }

  void sentByHand(UUID refundId, String transferReference, UUID actorId) {
    Refund refund = paymentStore.lockRefund(refundId);
    boolean allowed = refund.status() == RefundStatus.FAILED
        || (refund.method() == RefundMethod.MANUAL && refund.status() == RefundStatus.REQUESTED);
    if (!allowed) {
      throw new ApiException(ErrorCode.STATUS_CHANGED);
    }
    int changed = jdbcClient.sql("""
            update payments.refund
            set status = 'SENT', method = 'MANUAL', transfer_reference = :reference, sent_at = :now, next_attempt_at = null,
                updated_at = now()
            where id = :id and status = cast(:from as payments.refund_status)""")
        .param("reference", transferReference).param("now", at(clock.instant())).param("id", refundId)
        .param("from", refund.status().name()).update();
    if (changed == 0) {
      throw new ApiException(ErrorCode.STATUS_CHANGED);
    }
    announce(refund, "Transferred by hand: " + transferReference, actorId);
  }

  /** In a transaction. The provider's word counts even for a refund that had been given up. */
  void sent(UUID refundId, String providerRefundRef) {
    Refund refund = paymentStore.lockRefund(refundId);
    if (refund.status() == RefundStatus.SENT || refund.method() != RefundMethod.PROVIDER) {
      return;
    }
    int changed = jdbcClient.sql("""
            update payments.refund
            set status = 'SENT', provider_refund_ref = cast(:ref as varchar), sent_at = :now, next_attempt_at = null,
                failure_reason = null, updated_at = now()
            where id = :id and status = cast(:from as payments.refund_status)""")
        .param("ref", providerRefundRef).param("now", at(clock.instant())).param("id", refundId)
        .param("from", refund.status().name()).update();
    if (changed == 1) {
      announce(refund, null, null);
    }
  }

  private void announce(Refund refund, String note, UUID actorId) {
    paymentStore.addRefundHistory(refund.id(), refund.status(), RefundStatus.SENT, note, actorId);
    applicationEventPublisher.publishEvent(
        new RefundSent(refund.id(), refund.orderId(), paymentStore.payment(refund.paymentId()).orderNumber(),
            refund.accountId(), refund.amountPaise()));
  }

  /** In a transaction. Tries again later, or gives up after the last wait. */
  void failed(UUID refundId, String reason) {
    Refund refund = paymentStore.lockRefund(refundId);
    if (refund.method() != RefundMethod.PROVIDER
        || (refund.status() != RefundStatus.REQUESTED && refund.status() != RefundStatus.PROCESSING)) {
      return;
    }
    int failures = Math.max(1, refund.attempts());
    boolean givenUp = failures > WAITS.size();
    RefundStatus next = givenUp ? RefundStatus.FAILED : RefundStatus.REQUESTED;
    int changed = jdbcClient.sql("""
            update payments.refund
            set status = cast(:status as payments.refund_status), failure_reason = cast(:reason as varchar),
                next_attempt_at = cast(:next as timestamptz), updated_at = now()
            where id = :id and status = cast(:from as payments.refund_status)""")
        .param("status", next.name()).param("reason", PaymentStore.shortened(reason, 300))
        .param("next", givenUp ? null : clock.instant().plus(WAITS.get(failures - 1)).toString())
        .param("id", refundId).param("from", refund.status().name()).update();
    if (changed == 0) {
      return;
    }
    paymentStore.addRefundHistory(refundId, refund.status(), next, reason, null);
    if (givenUp) {
      log.error("Refund {} failed {} times: {}", refundId, failures, reason);
    }
  }

  private void processing(UUID refundId, String providerRefundRef) {
    Refund refund = paymentStore.lockRefund(refundId);
    if (refund.status() != RefundStatus.REQUESTED && refund.status() != RefundStatus.PROCESSING) {
      return; // the provider's message was faster
    }
    int changed = jdbcClient.sql("""
            update payments.refund
            set status = 'PROCESSING', provider_refund_ref = coalesce(cast(:ref as varchar), provider_refund_ref),
                next_attempt_at = :next, updated_at = now()
            where id = :id and status = cast(:from as payments.refund_status)""")
        .param("ref", providerRefundRef).param("next", at(clock.instant().plus(CHECK_AGAIN))).param("id", refundId)
        .param("from", refund.status().name()).update();
    if (changed == 1 && refund.status() == RefundStatus.REQUESTED) {
      paymentStore.addRefundHistory(refundId, RefundStatus.REQUESTED, RefundStatus.PROCESSING, null, null);
    }
  }

  private record Due(Refund refund, String providerPaymentRef) {}

  /** Takes one refund after the other, so a slow or failing one does not hold up the rest. */
  void sendDue() {
    PaymentGateway gateway = paymentGateway.getIfAvailable();
    if (gateway == null) {
      return;
    }
    while (true) {
      Due due = transactionTemplate.execute(tx -> takeNext());
      if (due == null) {
        return;
      }
      UUID id = due.refund().id();
      RefundResult result;
      try {
        result = due.refund().status() == RefundStatus.PROCESSING
            ? gateway.checkRefund(id)
            : gateway.refund(id, due.providerPaymentRef(), due.refund().amountPaise());
      } catch (RuntimeException e) {
        log.warn("Refund {} could not be sent or checked", id, e);
        if (due.refund().status() == RefundStatus.PROCESSING) {
          continue; // the provider has it; asking again comes later
        }
        // It may have arrived all the same; sending it again with the same ID is safe.
        result = new RefundResult(RefundState.FAILED, null, "The payment provider could not be reached");
      }
      RefundResult answer = result;
      transactionTemplate.executeWithoutResult(tx -> {
        switch (answer.state()) {
          case SENT -> sent(id, answer.providerRefundRef());
          case PROCESSING -> processing(id, answer.providerRefundRef());
          case FAILED -> failed(id, answer.failureReason());
        }
      });
    }
  }

  private Due takeNext() {
    Instant now = clock.instant();
    Refund refund = jdbcClient.sql("""
            select * from payments.refund
            where method = 'PROVIDER' and status in ('REQUESTED', 'PROCESSING') and next_attempt_at <= :now
            order by next_attempt_at limit 1 for update skip locked""")
        .param("now", at(now)).query(PaymentStore::refund).optional().orElse(null);
    if (refund == null) {
      return null;
    }
    jdbcClient.sql("""
            update payments.refund
            set next_attempt_at = :until, attempts = attempts + case when status = 'REQUESTED' then 1 else 0 end,
                updated_at = now()
            where id = :id""")
        .param("until", at(now.plus(RESERVED_FOR))).param("id", refund.id()).update();
    return new Due(refund, paymentStore.payment(refund.paymentId()).providerPaymentRef());
  }

  private static OffsetDateTime at(Instant instant) {
    return instant.atOffset(ZoneOffset.UTC);
  }
}
