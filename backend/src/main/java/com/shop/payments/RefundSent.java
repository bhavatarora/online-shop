package com.shop.payments;

import com.shop.shared.TenantContext;
import java.util.UUID;
import org.springframework.modulith.NamedInterface;

/** The money of a refund has gone to the customer. */
@NamedInterface("events")
public record RefundSent(UUID refundId, UUID orderId, String orderNumber, UUID accountId, long amountPaise, UUID tenantId) {

  public RefundSent(UUID refundId, UUID orderId, String orderNumber, UUID accountId, long amountPaise) {
    this(refundId, orderId, orderNumber, accountId, amountPaise, TenantContext.requireId());
  }
}
