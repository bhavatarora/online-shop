package com.shop.payments;

import java.util.UUID;
import org.springframework.modulith.NamedInterface;

/** The money of a refund has gone to the customer. */
@NamedInterface("events")
public record RefundSent(UUID refundId, UUID orderId, String orderNumber, UUID accountId, long amountPaise) {}
