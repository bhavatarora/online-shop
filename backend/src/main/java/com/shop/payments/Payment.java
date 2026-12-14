package com.shop.payments;

import java.time.Instant;
import java.util.UUID;

/** The provider references, the checkout address, the reference and the times can be null. */
public record Payment(
    UUID id, UUID orderId, UUID accountId, String orderNumber, PaymentMethod method, PaymentStatus status,
    long amountPaise, long refundedPaise, PaymentProvider provider, String providerOrderRef, String providerPaymentRef,
    String checkoutUrl, String reference, Instant paidAt, Instant receivedAt, Instant createdAt) {}
