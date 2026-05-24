package com.bidflow.auction.messaging;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record AuctionEvent(
        AuctionEventType eventType,
        UUID auctionId,
        String sellerId,
        String title,
        String status,
        BigDecimal currentPrice,
        Instant occurredAt
) {
}
