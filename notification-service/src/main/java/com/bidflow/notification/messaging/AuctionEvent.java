package com.bidflow.notification.messaging;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record AuctionEvent(
        String eventType,
        UUID auctionId,
        String sellerId,
        String title,
        String status,
        BigDecimal currentPrice,
        String leadingBidderId,
        String winningBidderId,
        UUID winningBidId,
        Instant occurredAt
) {
}
