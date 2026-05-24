package com.bidflow.bid.web.dto;

import com.bidflow.bid.domain.Bid;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record BidResponse(
        UUID id,
        UUID auctionId,
        String bidderId,
        BigDecimal amount,
        Instant placedAt
) {

    public static BidResponse from(Bid bid) {
        return new BidResponse(
                bid.getId(),
                bid.getAuctionId(),
                bid.getBidderId(),
                bid.getAmount(),
                bid.getPlacedAt()
        );
    }
}
