package com.bidflow.payment.infrastructure.messaging;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Anti-corruption DTO for auction-service Kafka payloads.
 */
public record AuctionOrderCreatedEvent(
        String eventType,
        UUID auctionId,
        String sellerId,
        String sellerUsername,
        String title,
        String status,
        BigDecimal currentPrice,
        String leadingBidderId,
        String winningBidderId,
        UUID winningBidId,
        String winningBidderUsername,
        Boolean reserveMet,
        UUID orderId,
        Instant occurredAt,
        Instant endsAt
) {
}
