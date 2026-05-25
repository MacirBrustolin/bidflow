package com.bidflow.auction.presentation.dto;

import com.bidflow.auction.domain.entity.Auction;
import com.bidflow.auction.domain.enums.AuctionStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record AuctionResponse(
        UUID id,
        String title,
        String description,
        String sellerId,
        String sellerUsername,
        AuctionStatus status,
        BigDecimal startingPrice,
        BigDecimal currentPrice,
        String leadingBidderId,
        String leadingBidderUsername,
        String winningBidderId,
        String winningBidderUsername,
        UUID winningBidId,
        Instant createdAt,
        Instant startedAt,
        Instant endedAt,
        Instant endsAt,
        BigDecimal minBidIncrement,
        boolean hasReserve,
        BigDecimal reservePrice,
        Boolean reserveMet,
        boolean watched
) {

    public static AuctionResponse from(Auction auction) {
        return from(auction, false, true, false);
    }

    public static AuctionResponse from(Auction auction, boolean watched, boolean showReserveAmount) {
        return from(auction, watched, showReserveAmount, false);
    }

    public static AuctionResponse from(
            Auction auction,
            boolean watched,
            boolean showReserveAmount,
            boolean forceShowReserve
    ) {
        var hasReserve = auction.hasReserve();
        BigDecimal reserve = null;
        if (hasReserve && (showReserveAmount || forceShowReserve)) {
            reserve = auction.getReservePrice();
        }
        return new AuctionResponse(
                auction.getId(),
                auction.getTitle(),
                auction.getDescription(),
                auction.getSellerId(),
                auction.getSellerUsername(),
                auction.getStatus(),
                auction.getStartingPrice(),
                auction.getCurrentPrice(),
                auction.getLeadingBidderId(),
                null,
                auction.getWinningBidderId(),
                null,
                auction.getWinningBidId(),
                auction.getCreatedAt(),
                auction.getStartedAt(),
                auction.getEndedAt(),
                auction.getEndsAt(),
                auction.getMinBidIncrement(),
                hasReserve,
                reserve,
                auction.getReserveMet(),
                watched
        );
    }
}
