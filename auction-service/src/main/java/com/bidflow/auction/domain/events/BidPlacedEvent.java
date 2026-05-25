package com.bidflow.auction.domain.events;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record BidPlacedEvent(
        UUID bidId,
        UUID auctionId,
        String bidderId,
        BigDecimal amount,
        Instant placedAt
) {
}
