package com.bidflow.auction.domain.events;

import com.bidflow.auction.domain.enums.AuctionEventType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record AuctionEvent(
        AuctionEventType eventType,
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
