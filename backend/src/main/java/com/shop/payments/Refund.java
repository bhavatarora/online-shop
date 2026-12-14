package com.shop.payments;

import java.time.Instant;
import java.util.UUID;

/** The references, failure reason, approver and sending time can be null. */
public record Refund(
    UUID id, UUID paymentId, UUID orderId, UUID accountId, long amountPaise, RefundReason reason, RefundMethod method,
    RefundStatus status, String providerRefundRef, String transferReference, UUID approvedBy, int attempts,
    String failureReason, Instant sentAt) {}
