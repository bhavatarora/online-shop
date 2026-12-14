package com.shop.payments;

import java.util.UUID;

/** Published once for an online payment, when the provider has confirmed the exact amount. */
public record PaymentSucceeded(UUID paymentId, UUID orderId) {}
