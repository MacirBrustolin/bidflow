package com.bidflow.payment.infrastructure.messaging;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PaymentEvent(
        String eventType,
        UUID paymentId,
        UUID orderId,
        UUID auctionId,
        String buyerId,
        String sellerId,
        BigDecimal amount,
        String gatewayReference,
        String failureReason,
        Instant occurredAt
) {
}
