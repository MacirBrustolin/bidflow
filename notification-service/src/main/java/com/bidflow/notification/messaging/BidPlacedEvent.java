package com.bidflow.notification.messaging;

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
