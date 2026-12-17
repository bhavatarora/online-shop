package com.shop.orders.domain;

import com.shop.cart.CartApi;
import com.shop.delivery.DeliveryApi;
import com.shop.inventory.InventoryApi;
import com.shop.inventory.StockLine;
import com.shop.orders.ActorType;
import com.shop.orders.CancelReason;
import com.shop.orders.OrderNotice;
import com.shop.orders.OrderStatus;
import com.shop.orders.domain.OrderData.Item;
import com.shop.payments.Payment;
import com.shop.payments.PaymentsApi;
import com.shop.payments.PaymentsApi.RefundRequest;
import com.shop.payments.RefundReason;
import com.shop.shared.ApiException;
import com.shop.shared.ErrorCode;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** The status changes of an order, each together with its stock, payment and history. The order row is locked before. */
@Component
@Transactional(propagation = Propagation.MANDATORY)
class OrderLifecycle {

  private final OrderStore orderStore;
  private final InventoryApi inventoryApi;
  private final PaymentsApi paymentsApi;
  private final CartApi cartApi;
  private final DeliveryApi deliveryApi;
  private final OrderNotices orderNotices;

  OrderLifecycle(
      OrderStore orderStore, InventoryApi inventoryApi, PaymentsApi paymentsApi, CartApi cartApi, DeliveryApi deliveryApi,
      OrderNotices orderNotices) {
    this.orderStore = orderStore;
    this.inventoryApi = inventoryApi;
    this.paymentsApi = paymentsApi;
    this.cartApi = cartApi;
    this.deliveryApi = deliveryApi;
    this.orderNotices = orderNotices;
  }

  /** A packed order's items go back on the shelf at once, and its booked parcel is cancelled. */
  void cancel(OrderData order, CancelReason reason, String note, ActorType actor, UUID actorId) {
    change(order, OrderStatus.CANCELLED, reason, note, actor, actorId);
    if (order.status() == OrderStatus.PACKED) {
      inventoryApi.returnToStock(order.reservationId(), stockLines(order));
      deliveryApi.cancelBooking(order.id(), actorId);
    } else {
      inventoryApi.release(order.reservationId());
    }
    long refundedPaise = 0;
    switch (order.paymentMethod()) {
      case COD -> paymentsApi.codNotCollected(order.id(), actorId);
      case ONLINE, DIRECT -> {
        if (order.paymentId() == null) {
          paymentsApi.abandonOnline(order.id(), "Order cancelled");
        } else {
          refundedPaise = refundAll(order, actorId);
        }
      }
    }
    // A customer who placed a newer order instead needs no message about the one it replaced.
    if (reason != CancelReason.REPLACED) {
      orderNotices.cancelled(order, refundedPaise);
    }
  }

  List<StockLine> stockLines(OrderData order) {
    return orderStore.items(order.id()).stream().map(i -> new StockLine(i.variantId(), i.quantity())).toList();
  }

  /** What is being refunded. */
  private long refundAll(OrderData order, UUID actorId) {
    Payment payment = paymentsApi.payments(order.id()).stream().filter(p -> p.id().equals(order.paymentId())).findFirst()
        .orElseThrow();
    long leftPaise = payment.amountPaise() - payment.refundedPaise();
    if (leftPaise > 0) {
      paymentsApi.refund(new RefundRequest(
          payment.id(), leftPaise, RefundReason.CANCELLED, "cancel:" + order.id(), order.id(), actorId));
    }
    return leftPaise;
  }

  void confirmPaid(OrderData order, UUID paymentId) {
    inventoryApi.confirm(order.reservationId());
    becomeConfirmed(order, paymentId, null);
  }

  /** Paid after the hold was over, while the items are still there. False if they are not. */
  boolean confirmPaidLate(OrderData order, UUID paymentId) {
    // One attempt that holds everything or nothing: checking first and reserving after could lose the last item in
    // between, and the payment would then be neither confirmed nor refunded.
    UUID reservationId = inventoryApi.tryReserve(order.id(), null, stockLines(order)).orElse(null);
    if (reservationId == null) {
      return false;
    }
    inventoryApi.confirm(reservationId);
    orderStore.setReservation(order.id(), reservationId);
    becomeConfirmed(order, paymentId, "Paid after the time limit; the items were still available");
    return true;
  }

  private void becomeConfirmed(OrderData order, UUID paymentId, String note) {
    change(order, OrderStatus.CONFIRMED, null, note, ActorType.SYSTEM, null);
    orderStore.setPayment(order.id(), paymentId);
    cartApi.removeOrdered(order.accountId(), orderStore.items(order.id()).stream().map(Item::variantId).toList());
    orderNotices.publish(order, OrderNotice.Type.PLACED);
  }

  void change(
      OrderData order, OrderStatus to, CancelReason reason, String note, ActorType actor, UUID actorId) {
    if (!orderStore.changeStatus(order, to, reason)) {
      throw new ApiException(ErrorCode.STATUS_CHANGED);
    }
    orderStore.addHistory(order.id(), order.status(), to, note, actor, actorId);
  }
}
