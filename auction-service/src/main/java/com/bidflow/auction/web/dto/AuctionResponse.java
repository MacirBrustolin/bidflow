package com.bidflow.auction.web.dto;

import com.bidflow.auction.domain.Auction;
import com.bidflow.auction.domain.AuctionStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record AuctionResponse(
        UUID id,
        String title,
        String description,
        String sellerId,
        AuctionStatus status,
        BigDecimal startingPrice,
        BigDecimal currentPrice,
        String leadingBidderId,
        String winningBidderId,
        UUID winningBidId,
        Instant createdAt,
        Instant startedAt,
        Instant endedAt
) {

    public static AuctionResponse from(Auction auction) {
        return new AuctionResponse(
                auction.getId(),
                auction.getTitle(),
                auction.getDescription(),
                auction.getSellerId(),
                auction.getStatus(),
                auction.getStartingPrice(),
                auction.getCurrentPrice(),
                auction.getLeadingBidderId(),
                auction.getWinningBidderId(),
                auction.getWinningBidId(),
                auction.getCreatedAt(),
                auction.getStartedAt(),
                auction.getEndedAt()
        );
    }
}
