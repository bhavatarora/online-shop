package com.shop.payments.domain;

import com.shop.payments.Payment;
import com.shop.payments.PaymentMethod;
import com.shop.payments.PaymentStatus;
import com.shop.payments.PaymentSucceeded;
import com.shop.payments.domain.PaymentGateway.PaymentResult;
import java.time.Clock;
import java.time.Duration;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Results of online payments. The provider's message, the check when the customer returns and the regular job all come
 * here, in any order and as often as they like; a payment becomes PAID once.
 */
@Component
class OnlinePayments {

  private static final Logger log = LoggerFactory.getLogger(OnlinePayments.class);
  private static final Duration CHECK_FOR = Duration.ofHours(24);

  private final PaymentStore paymentStore;
  private final ObjectProvider<PaymentGateway> paymentGateway;
  private final JdbcClient jdbcClient;
  private final TransactionTemplate transactionTemplate;
  private final ApplicationEventPublisher applicationEventPublisher;
  private final Clock clock;

  OnlinePayments(
      PaymentStore paymentStore, ObjectProvider<PaymentGateway> paymentGateway, JdbcClient jdbcClient,
      TransactionTemplate transactionTemplate, ApplicationEventPublisher applicationEventPublisher, Clock clock) {
    this.paymentStore = paymentStore;
    this.paymentGateway = paymentGateway;
    this.jdbcClient = jdbcClient;
    this.transactionTemplate = transactionTemplate;
    this.applicationEventPublisher = applicationEventPublisher;
    this.clock = clock;
  }

  /** In a transaction. */
  void succeeded(UUID paymentId, String providerPaymentRef, long amountPaise) {
    Payment payment = paymentStore.lockPayment(paymentId);
    if (payment.method() != PaymentMethod.ONLINE || payment.status() == PaymentStatus.PAID) {
      return;
    }
    if (amountPaise != payment.amountPaise()) {
      log.error("Payment {} of order {}: the provider reports {} paise instead of {}; not accepted",
          paymentId, payment.orderNumber(), amountPaise, payment.amountPaise());
      return;
    }
    int changed = jdbcClient.sql("""
            update payments.payment
            set status = 'PAID', provider_payment_ref = :ref, paid_at = :now, updated_at = now()
            where id = :id and status in ('PENDING', 'NOT_COMPLETED')""")
        .param("ref", providerPaymentRef).param("now", clock.instant().atOffset(ZoneOffset.UTC)).param("id", paymentId)
        .update();
    if (changed == 0) {
      return; // not in a status that can become paid, whatever was read before
    }
    paymentStore.addPaymentHistory(paymentId, payment.status(), PaymentStatus.PAID, null, null);
    applicationEventPublisher.publishEvent(new PaymentSucceeded(paymentId, payment.orderId()));
  }

  /** In a transaction. The customer can try again with a new attempt. */
  void failed(UUID paymentId, String note) {
    int changed = jdbcClient.sql("""
            update payments.payment set status = 'NOT_COMPLETED', updated_at = now()
            where id = :id and method = 'ONLINE' and status = 'PENDING'""")
        .param("id", paymentId).update();
    if (changed == 1) {
      paymentStore.addPaymentHistory(paymentId, PaymentStatus.PENDING, PaymentStatus.NOT_COMPLETED, note, null);
    }
  }

  /** Not in a transaction, because it waits for the provider. */
  void check(UUID paymentId) {
    Payment payment = paymentStore.payment(paymentId);
    PaymentGateway gateway = paymentGateway.getIfAvailable();
    if (gateway == null || payment.method() != PaymentMethod.ONLINE || payment.status() == PaymentStatus.PAID
        || payment.providerOrderRef() == null || payment.provider() != gateway.provider()) {
      return;
    }
    PaymentResult result = gateway.check(payment.providerOrderRef());
    transactionTemplate.executeWithoutResult(tx -> {
      switch (result.state()) {
        case PAID -> succeeded(paymentId, result.providerPaymentRef(), result.amountPaise());
        case FAILED -> failed(paymentId, "Reported by the payment provider");
        case OPEN -> { }
      }
    });
  }

  /** Finds payments whose message from the provider never arrived. */
  void checkOpenPayments() {
    List<UUID> open = jdbcClient.sql("""
            select id from payments.payment
            where method = 'ONLINE' and status in ('PENDING', 'NOT_COMPLETED') and provider_order_ref is not null
              and created_at > :since
            order by id""")
        .param("since", clock.instant().minus(CHECK_FOR).atOffset(ZoneOffset.UTC)).query(UUID.class).list();
    for (UUID id : open) {
      try {
        check(id);
      } catch (RuntimeException e) {
        log.warn("Payment {} could not be checked; the next run tries again", id, e);
      }
    }
  }
}
