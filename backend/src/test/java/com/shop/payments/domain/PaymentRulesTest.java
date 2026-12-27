package com.shop.payments.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.shop.ShopTest;
import com.shop.TestClock;
import com.shop.TestOrders;
import com.shop.TestOrders.TestOrder;
import com.shop.shared.Ids;
import com.shop.payments.Payment;
import com.shop.payments.PaymentProvider;
import com.shop.payments.PaymentStatus;
import com.shop.payments.PaymentSucceeded;
import com.shop.payments.PaymentsApi;
import com.shop.payments.PaymentsApi.RefundRequest;
import com.shop.payments.Refund;
import com.shop.payments.RefundMethod;
import com.shop.payments.RefundReason;
import com.shop.payments.RefundSent;
import com.shop.payments.RefundStatus;
import com.shop.payments.domain.PaymentGateway.CreatedPayment;
import com.shop.payments.domain.PaymentGateway.PaymentResult;
import com.shop.payments.domain.PaymentGateway.PaymentState;
import com.shop.payments.domain.PaymentGateway.RefundResult;
import com.shop.payments.domain.PaymentGateway.RefundState;
import com.shop.shared.TenantContext;
import com.shop.shared.ApiException;
import com.shop.shared.ErrorCode;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

/** The rules with a provider whose answers the tests decide. */
@ShopTest
@TestPropertySource(properties = "shop.payments.provider=none")
@RecordApplicationEvents
class PaymentRulesTest {

  static final UUID ADMIN = UUID.randomUUID();
  static final long TOTAL = 100_000;

  @MockitoBean PaymentGateway paymentGateway;
  @Autowired PaymentsApi paymentsApi;
  @Autowired OnlinePayments onlinePayments;
  @Autowired Refunds refunds;
  @Autowired ProviderMessages providerMessages;
  @Autowired JdbcClient jdbcClient;
  @Autowired TransactionTemplate transactionTemplate;
  @Autowired TestClock testClock;
  @Autowired ApplicationEvents applicationEvents;

  TestOrder order;

  @BeforeEach
  void anOrderAndAProvider() {
    order = TestOrders.create(jdbcClient, TOTAL);
    when(paymentGateway.provider()).thenReturn(PaymentProvider.SIMULATOR);
    when(paymentGateway.create(any(), any(), anyLong(), any()))
        .thenAnswer(c -> new CreatedPayment("ref-" + c.getArgument(0), "https://pay.example.com/" + c.getArgument(0)));
  }

  @AfterEach
  void cleanUp() {
    testClock.reset();
    TestOrders.deleteAll(jdbcClient);
  }

  private <T> T tx(Supplier<T> action) {
    return transactionTemplate.execute(t -> action.get());
  }

  private void run(Runnable action) {
    transactionTemplate.executeWithoutResult(t -> action.run());
  }

  private void refused(ErrorCode code, Runnable action) {
    assertThatThrownBy(() -> run(action))
        .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo(code));
  }

  private UUID online() {
    UUID id = tx(() -> paymentsApi.startOnline(order.id(), order.accountId(), order.number(), TOTAL));
    TestOrders.belongsTo(jdbcClient, id, order);
    return id;
  }

  private UUID paidOnline() {
    UUID id = online();
    run(() -> onlinePayments.succeeded(id, "pay-" + id, TOTAL));
    return id;
  }

  private UUID cod() {
    return tx(() -> paymentsApi.startCod(order.id(), order.accountId(), order.number(), TOTAL));
  }

  private UUID refund(UUID payment, long amount, String key) {
    return tx(() -> paymentsApi.refund(new RefundRequest(payment, amount, RefundReason.CANCELLED, key, null, ADMIN)));
  }

  private Payment payment(UUID id) {
    return paymentsApi.payments(order.id()).stream().filter(p -> p.id().equals(id)).findFirst().orElseThrow();
  }

  private Refund onlyRefund() {
    return paymentsApi.refunds(order.id()).getFirst();
  }

  private long events(Class<?> type) {
    return applicationEvents.stream(type).count();
  }

  // Online payments

  @Test
  void theOpenAttemptIsUsedAgainAndAFailedOneIsReplaced() {
    UUID first = online();
    assertThat(online()).isEqualTo(first);
    run(() -> onlinePayments.failed(first, "Refused"));
    UUID second = online();
    assertThat(second).isNotEqualTo(first);
    assertThat(payment(first).status()).isEqualTo(PaymentStatus.NOT_COMPLETED);
    assertThat(payment(second).status()).isEqualTo(PaymentStatus.PENDING);
  }

  @Test
  void thePaymentPageIsCreatedOnce() {
    UUID id = online();
    String page = paymentsApi.paymentPage(id);
    assertThat(page).isEqualTo("https://pay.example.com/" + id);
    assertThat(paymentsApi.paymentPage(id)).isEqualTo(page);
    verify(paymentGateway, times(1)).create(eq(id), eq(order.number()), eq(TOTAL),
        eq("http://localhost:3000/orders/" + order.number() + "/result"));
    run(() -> onlinePayments.succeeded(id, "p", TOTAL));
    assertThatThrownBy(() -> paymentsApi.paymentPage(id)).isInstanceOf(ApiException.class);
  }

  @Test
  void theProviderIsNeverAskedWithATransactionOpen() {
    UUID id = online();
    assertThatThrownBy(() -> run(() -> paymentsApi.paymentPage(id))).isInstanceOf(IllegalTransactionStateException.class);
    assertThatThrownBy(() -> run(() -> paymentsApi.checkWithProvider(id))).isInstanceOf(IllegalTransactionStateException.class);
  }

  @Test
  void successIsRecordedOnceHoweverOftenItIsReported() throws Exception {
    UUID id = online();
    try (var pool = Executors.newFixedThreadPool(8)) {
      List<Callable<Void>> reports = new ArrayList<>();
      for (int i = 0; i < 8; i++) {
        reports.add(() -> {
          TenantContext.run(TenantContext.DEFAULT_TENANT, () -> run(() -> onlinePayments.succeeded(id, "pay-1", TOTAL)));
          return null;
        });
      }
      for (var report : pool.invokeAll(reports)) {
        report.get();
      }
    }
    assertThat(payment(id).status()).isEqualTo(PaymentStatus.PAID);
    assertThat(payment(id).paidAt()).isNotNull();
    assertThat(jdbcClient.sql("select count(*) from payments.payment_history where new_status = 'PAID'")
        .query(Long.class).single()).isEqualTo(1);
    run(() -> onlinePayments.failed(id, "Too late")); // a late failure does not undo it
    assertThat(payment(id).status()).isEqualTo(PaymentStatus.PAID);
  }

  @Test
  void aWrongAmountIsNotAccepted() {
    UUID id = online();
    run(() -> onlinePayments.succeeded(id, "p", TOTAL - 1));
    run(() -> onlinePayments.succeeded(id, "p", TOTAL + 1));
    assertThat(payment(id).status()).isEqualTo(PaymentStatus.PENDING);
    assertThat(events(PaymentSucceeded.class)).isZero();
  }

  @Test
  void aPaymentForAnAbandonedAttemptStillCounts() {
    UUID id = online();
    run(() -> paymentsApi.abandonOnline(order.id(), "Order cancelled"));
    assertThat(payment(id).status()).isEqualTo(PaymentStatus.NOT_COMPLETED);
    run(() -> onlinePayments.succeeded(id, "p", TOTAL));
    assertThat(payment(id).status()).isEqualTo(PaymentStatus.PAID);
    assertThat(applicationEvents.stream(PaymentSucceeded.class)).containsExactly(new PaymentSucceeded(id, order.id()));
  }

  @Test
  void theRegularCheckFindsPaymentsOfTheLast24Hours() {
    UUID id = online();
    onlinePayments.checkOpenPayments();
    verify(paymentGateway, never()).check(any()); // the customer never reached the payment page
    paymentsApi.paymentPage(id);
    when(paymentGateway.check("ref-" + id)).thenThrow(new IllegalStateException("provider is down"));
    onlinePayments.checkOpenPayments(); // goes on
    org.mockito.Mockito.reset(paymentGateway);
    when(paymentGateway.provider()).thenReturn(PaymentProvider.SIMULATOR);
    when(paymentGateway.check("ref-" + id)).thenReturn(new PaymentResult(PaymentState.OPEN, null, 0));
    onlinePayments.checkOpenPayments();
    assertThat(payment(id).status()).isEqualTo(PaymentStatus.PENDING);

    when(paymentGateway.check("ref-" + id)).thenReturn(new PaymentResult(PaymentState.PAID, "pay-9", TOTAL));
    testClock.advance(Duration.ofHours(25));
    onlinePayments.checkOpenPayments();
    assertThat(payment(id).status()).isEqualTo(PaymentStatus.PENDING);
    testClock.reset();
    onlinePayments.checkOpenPayments();
    assertThat(payment(id).status()).isEqualTo(PaymentStatus.PAID);
    assertThat(payment(id).providerPaymentRef()).isEqualTo("pay-9");
  }

  // Cash on delivery and direct payments

  @Test
  void cashIsCollectedAndThenReceivedFromTheCourier() {
    UUID id = cod();
    refused(ErrorCode.STATUS_CHANGED, () -> paymentsApi.codReceived(id, "C1", ADMIN));
    run(() -> paymentsApi.codCollected(order.id(), ADMIN));
    refused(ErrorCode.STATUS_CHANGED, () -> paymentsApi.codNotCollected(order.id(), ADMIN));
    run(() -> paymentsApi.codPendingAgain(order.id(), "Wrong order", ADMIN));
    run(() -> paymentsApi.codNotCollected(order.id(), ADMIN));
    run(() -> paymentsApi.codPendingAgain(order.id(), "Sent again", ADMIN));
    run(() -> paymentsApi.codCollected(order.id(), ADMIN));
    refused(ErrorCode.VALIDATION_FAILED, () -> paymentsApi.codReceived(id, " ", ADMIN));
    run(() -> paymentsApi.codReceived(id, "COURIER-77", ADMIN));
    assertThat(payment(id).status()).isEqualTo(PaymentStatus.RECEIVED);
    assertThat(payment(id).reference()).isEqualTo("COURIER-77");
    refused(ErrorCode.STATUS_CHANGED, () -> paymentsApi.codPendingAgain(order.id(), "x", ADMIN));
  }

  @Test
  void directPaymentsNeedAReference() {
    refused(ErrorCode.VALIDATION_FAILED,
        () -> paymentsApi.recordDirect(order.id(), order.accountId(), order.number(), TOTAL, "", ADMIN));
    UUID id = tx(() -> paymentsApi.recordDirect(order.id(), order.accountId(), order.number(), TOTAL, "UPI 123", ADMIN));
    assertThat(payment(id).status()).isEqualTo(PaymentStatus.PAID);
    assertThat(payment(id).paidAt()).isNotNull();
  }

  // Refunds

  @Test
  void allRefundsTogetherAreNeverMoreThanThePayment() throws Exception {
    UUID id = paidOnline();
    int accepted = 0;
    try (var pool = Executors.newFixedThreadPool(10)) {
      List<Callable<Boolean>> requests = new ArrayList<>();
      for (int i = 0; i < 10; i++) {
        String key = "return:" + i;
        requests.add(() -> TenantContext.call(TenantContext.DEFAULT_TENANT, () -> {
          try {
            refund(id, 30_000, key);
            return true;
          } catch (ApiException e) {
            assertThat(e.code()).isEqualTo(ErrorCode.REFUND_TOO_HIGH);
            return false;
          }
        }));
      }
      for (var request : pool.invokeAll(requests)) {
        accepted += request.get() ? 1 : 0;
      }
    }
    assertThat(accepted).isEqualTo(3);
    assertThat(payment(id).refundedPaise()).isEqualTo(90_000);
    refused(ErrorCode.REFUND_TOO_HIGH, () -> refund(id, 10_001, "last"));
    refund(id, 10_000, "last");
    assertThat(payment(id).refundedPaise()).isEqualTo(TOTAL);
  }

  @Test
  void theSameRequestGivesTheSameRefund() {
    UUID id = paidOnline();
    UUID refund = refund(id, TOTAL, "cancel:1");
    assertThat(refund(id, TOTAL, "cancel:1")).isEqualTo(refund);
    assertThat(payment(id).refundedPaise()).isEqualTo(TOTAL);
    refused(ErrorCode.KEY_REUSED, () -> refund(id, 1, "cancel:1"));
  }

  @Test
  void onlyMoneyTheShopHasIsRefunded() {
    UUID unpaid = online();
    refused(ErrorCode.STATUS_CHANGED, () -> refund(unpaid, 1, "a"));
    UUID cash = cod();
    refused(ErrorCode.STATUS_CHANGED, () -> refund(cash, 1, "b"));
    run(() -> paymentsApi.codCollected(order.id(), ADMIN));
    refund(cash, 1_000, "b");
    refused(ErrorCode.STATUS_CHANGED, () -> paymentsApi.codPendingAgain(order.id(), "x", ADMIN));
  }

  @Test
  void aManualRefundWaitsForTheAdmin() {
    UUID cash = cod();
    run(() -> paymentsApi.codCollected(order.id(), ADMIN));
    UUID refund = refund(cash, 1_000, "return:1");
    assertThat(onlyRefund().method()).isEqualTo(RefundMethod.MANUAL);
    refunds.sendDue();
    verify(paymentGateway, never()).refund(any(), any(), anyLong());
    refused(ErrorCode.VALIDATION_FAILED, () -> paymentsApi.refundSentByHand(refund, "", ADMIN));
    run(() -> paymentsApi.refundSentByHand(refund, "UTR 998", ADMIN));
    assertThat(onlyRefund().status()).isEqualTo(RefundStatus.SENT);
    assertThat(onlyRefund().transferReference()).isEqualTo("UTR 998");
    refused(ErrorCode.STATUS_CHANGED, () -> paymentsApi.refundSentByHand(refund, "UTR 999", ADMIN));
    assertThat(applicationEvents.stream(RefundSent.class))
        .containsExactly(new RefundSent(refund, order.id(), order.number(), order.accountId(), 1_000));
  }

  @Test
  void theJobSendsARefundAndLaterSeesThatItArrived() {
    UUID id = paidOnline();
    UUID refund = refund(id, 5_000, "r");
    when(paymentGateway.refund(refund, "pay-" + id, 5_000)).thenReturn(new RefundResult(RefundState.PROCESSING, "rf-1", null));
    when(paymentGateway.checkRefund(refund)).thenReturn(new RefundResult(RefundState.SENT, "rf-1", null));
    refunds.sendDue();
    assertThat(onlyRefund().status()).isEqualTo(RefundStatus.PROCESSING);
    refunds.sendDue(); // not yet
    verify(paymentGateway, never()).checkRefund(any());
    testClock.advance(Duration.ofSeconds(61));
    refunds.sendDue();
    assertThat(onlyRefund().status()).isEqualTo(RefundStatus.SENT);
    run(() -> refunds.sent(refund, "rf-1")); // the provider's message comes as well
    assertThat(events(RefundSent.class)).isEqualTo(1);
    verify(paymentGateway, times(1)).refund(any(), any(), anyLong());
  }

  @Test
  void failuresAreRetriedFiveTimesThenTheAdminDecides() {
    UUID id = paidOnline();
    UUID refund = refund(id, 5_000, "r");
    when(paymentGateway.refund(any(), any(), anyLong())).thenThrow(new IllegalStateException("provider is down"));
    Duration[] waits = {Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(30), Duration.ofHours(2), Duration.ofHours(12)};
    refunds.sendDue();
    for (int i = 0; i < waits.length; i++) {
      assertThat(onlyRefund().status()).as("after failure " + (i + 1)).isEqualTo(RefundStatus.REQUESTED);
      testClock.advance(waits[i].minusSeconds(5));
      refunds.sendDue();
      verify(paymentGateway, times(i + 1)).refund(any(), any(), anyLong());
      testClock.advance(Duration.ofSeconds(6));
      refunds.sendDue();
      verify(paymentGateway, times(i + 2)).refund(any(), any(), anyLong());
    }
    assertThat(onlyRefund().status()).isEqualTo(RefundStatus.FAILED);
    assertThat(onlyRefund().failureReason()).contains("could not be reached");
    testClock.advance(Duration.ofDays(2));
    refunds.sendDue();
    verify(paymentGateway, times(6)).refund(any(), any(), anyLong());
    assertThat(payment(id).refundedPaise()).isEqualTo(5_000); // still promised to the customer

    run(() -> paymentsApi.retryRefund(refund, ADMIN));
    refunds.sendDue();
    verify(paymentGateway, times(7)).refund(any(), any(), anyLong());
    assertThat(onlyRefund().status()).isEqualTo(RefundStatus.REQUESTED);
    refused(ErrorCode.STATUS_CHANGED, () -> paymentsApi.retryRefund(refund, ADMIN));
    refused(ErrorCode.STATUS_CHANGED, () -> paymentsApi.refundSentByHand(refund, "UTR", ADMIN)); // could be paid twice
  }

  @Test
  void aFailedRefundCanBeSentByHand() {
    UUID refund = refund(paidOnline(), 5_000, "r");
    jdbcClient.sql("update payments.refund set status = 'FAILED', next_attempt_at = null").update();
    run(() -> paymentsApi.refundSentByHand(refund, "UTR 5", ADMIN));
    assertThat(onlyRefund().status()).isEqualTo(RefundStatus.SENT);
    assertThat(onlyRefund().method()).isEqualTo(RefundMethod.MANUAL);
  }

  @Test
  void twoCopiesOfTheJobSendEachRefundOnce() throws Exception {
    UUID id = paidOnline();
    for (int i = 0; i < 6; i++) {
      refund(id, 1_000, "r" + i);
    }
    when(paymentGateway.refund(any(), any(), anyLong())).thenReturn(new RefundResult(RefundState.SENT, null, null));
    try (var pool = Executors.newFixedThreadPool(2)) {
      for (var job : pool.invokeAll(List.<Callable<Void>>of(
          () -> { TenantContext.run(TenantContext.DEFAULT_TENANT, refunds::sendDue); return null; },
          () -> { TenantContext.run(TenantContext.DEFAULT_TENANT, refunds::sendDue); return null; }))) {
        job.get();
      }
    }
    verify(paymentGateway, times(6)).refund(any(), any(), anyLong());
    assertThat(paymentsApi.refunds(order.id())).allMatch(r -> r.status() == RefundStatus.SENT);
  }

  @Test
  void aMessageAboutARefundTheShopDoesNotKnowIsNotedAndAccepted() {
    byte[] body = "a refund made in the provider's dashboard".getBytes(java.nio.charset.StandardCharsets.UTF_8);
    when(paymentGateway.verify(any(), any())).thenReturn(new PaymentGateway.ProviderEventData(
        "ev-unknown-refund", com.shop.payments.ProviderEvent.REFUND_SENT, null, null, Ids.newId(), 500));
    // Refusing it would make the provider send it again and again; it is kept once, like any message.
    providerMessages.receive("simulator", new org.springframework.http.HttpHeaders(), body);
    providerMessages.receive("simulator", new org.springframework.http.HttpHeaders(), body);
    assertThat(jdbcClient.sql("select count(*) from payments.provider_message where provider_event_id = 'ev-unknown-refund'")
        .query(Long.class).single()).isEqualTo(1);
  }
}
