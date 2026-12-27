package com.shop.payments;

import com.shop.shared.TenantContext;
import java.util.UUID;

/** Published once for an online payment, when the provider has confirmed the exact amount. */
public record PaymentSucceeded(UUID paymentId, UUID orderId, UUID tenantId) {

  public PaymentSucceeded(UUID paymentId, UUID orderId) {
    this(paymentId, orderId, TenantContext.requireId());
  }
}
