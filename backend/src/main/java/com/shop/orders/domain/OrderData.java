package com.shop.orders.domain;

import com.shop.customer.CustomerApi.DeliveryAddress;
import com.shop.orders.CancelReason;
import com.shop.orders.OrderSource;
import com.shop.orders.OrderStatus;
import com.shop.orders.ReturnPolicy;
import com.shop.payments.PaymentMethod;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** {@code paymentId}, {@code expiresAt}, {@code cancelReason} and {@code deliveredOn} can be null. */
record OrderData(
    UUID id, String number, UUID accountId, OrderSource source, OrderStatus status, PaymentMethod paymentMethod,
    long itemsTotalPaise, long discountPaise, long deliveryChargePaise, long totalPaise, DeliveryAddress address,
    ReturnPolicy returnPolicy, UUID reservationId, UUID paymentId, Instant expiresAt, CancelReason cancelReason,
    LocalDate deliveredOn, UUID checkoutKey, Instant placedAt) {

  /** {@code size}, {@code colour} and {@code sku} can be null. */
  record Item(
      UUID id, UUID variantId, String name, String size, String colour, String sku, long mrpPaise, long unitPricePaise,
      int quantity) {}

  record StatusChange(OrderStatus status, Instant at) {}
}
