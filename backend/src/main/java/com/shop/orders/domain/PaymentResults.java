package com.shop.orders.domain;

import com.shop.orders.CancelReason;
import com.shop.orders.OrderStatus;
import com.shop.payments.Payment;
import com.shop.payments.PaymentSucceeded;
import com.shop.payments.PaymentsApi;
import com.shop.payments.PaymentsApi.RefundRequest;
import com.shop.payments.RefundReason;
import com.shop.shared.AccountLock;
import java.util.UUID;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/** What a successful online payment means for the order, whatever has happened to the order in the meantime. */
@Component
class PaymentResults {

  private final OrderStore orderStore;
  private final OrderLifecycle orderLifecycle;
  private final PaymentsApi paymentsApi;
  private final AccountLock accountLock;

  PaymentResults(
      OrderStore orderStore, OrderLifecycle orderLifecycle, PaymentsApi paymentsApi, AccountLock accountLock) {
    this.orderStore = orderStore;
    this.orderLifecycle = orderLifecycle;
    this.paymentsApi = paymentsApi;
    this.accountLock = accountLock;
  }

  @ApplicationModuleListener
  void on(PaymentSucceeded event) {
    accountLock.lock(orderStore.find(event.orderId()).orElseThrow().accountId());
    OrderData order = orderStore.lock(event.orderId()).orElseThrow();
    if (event.paymentId().equals(order.paymentId())) {
      return; // handled before
    }
    if (order.status() == OrderStatus.AWAITING_PAYMENT) {
      orderLifecycle.confirmPaid(order, event.paymentId());
    } else if (order.status() != OrderStatus.CANCELLED) {
      refund(order, event.paymentId(), RefundReason.DUPLICATE_PAYMENT);
    } else if (order.paymentId() != null || order.cancelReason() != CancelReason.EXPIRED
        || orderStore.hasNewerOrder(order) || !orderLifecycle.confirmPaidLate(order, event.paymentId())) {
      refund(order, event.paymentId(), RefundReason.LATE_PAYMENT);
    }
  }

  private void refund(OrderData order, UUID paymentId, RefundReason reason) {
    Payment payment = paymentsApi.payments(order.id()).stream().filter(p -> p.id().equals(paymentId)).findFirst().orElseThrow();
    paymentsApi.refund(new RefundRequest(paymentId, payment.amountPaise(), reason, "payment:" + paymentId, null, null));
  }
}
