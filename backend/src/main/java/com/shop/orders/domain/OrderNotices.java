package com.shop.orders.domain;

import com.shop.orders.OrderNotice;
import com.shop.orders.OrderNotice.Line;
import com.shop.orders.OrderNotice.Payment;
import com.shop.orders.OrderNotice.Type;
import com.shop.orders.OrderSource;
import com.shop.shared.Ids;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Tells the customer, in the transaction of the change, so the notice exists exactly when the change does. */
@Component
@Transactional(propagation = Propagation.MANDATORY)
class OrderNotices {

  private final OrderStore orderStore;
  private final ApplicationEventPublisher applicationEventPublisher;

  OrderNotices(OrderStore orderStore, ApplicationEventPublisher applicationEventPublisher) {
    this.orderStore = orderStore;
    this.applicationEventPublisher = applicationEventPublisher;
  }

  void publish(OrderData o, Type type) {
    publish(o, type, 0, null, null);
  }

  void cancelled(OrderData o, long refundPaise) {
    publish(o, Type.CANCELLED, refundPaise, null, null);
  }

  void shipped(OrderData o, String courier, String trackingNumber) {
    publish(o, Type.SHIPPED, 0, courier, trackingNumber);
  }

  private void publish(OrderData o, Type type, long refundPaise, String courier, String trackingNumber) {
    applicationEventPublisher.publishEvent(new OrderNotice(Ids.newId(), type, o.id(), o.number(), o.accountId(),
        o.source() == OrderSource.WEBSITE, Payment.valueOf(o.paymentMethod().name()), o.totalPaise(), refundPaise, courier,
        trackingNumber, orderStore.items(o.id()).stream()
            .map(i -> new Line(i.name(), i.size(), i.colour(), i.quantity())).toList()));
  }
}
