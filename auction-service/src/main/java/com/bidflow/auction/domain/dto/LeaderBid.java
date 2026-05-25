package com.bidflow.auction.domain.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record LeaderBid(
        UUID id,
        UUID auctionId,
        String bidderId,
        String bidderUsername,
        BigDecimal amount,
        Instant placedAt
) {
}
