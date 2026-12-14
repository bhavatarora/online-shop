package com.shop.payments;

import java.util.UUID;

public record RefundSent(UUID refundId, UUID orderId, UUID accountId, long amountPaise) {}
