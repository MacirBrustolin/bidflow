package com.bidflow.auction.presentation.dto;

import com.bidflow.auction.domain.entity.AuctionOrder;
import com.bidflow.auction.domain.enums.OrderStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record OrderResponse(
        UUID id,
        UUID auctionId,
        String sellerId,
        String sellerUsername,
        String buyerId,
        String buyerUsername,
        BigDecimal amount,
        OrderStatus status,
        Instant createdAt,
        Instant paidAt
) {

    public static OrderResponse from(AuctionOrder order) {
        return new OrderResponse(
                order.getId(),
                order.getAuctionId(),
                order.getSellerId(),
                order.getSellerUsername(),
                order.getBuyerId(),
                order.getBuyerUsername(),
                order.getAmount(),
                order.getStatus(),
                order.getCreatedAt(),
                order.getPaidAt()
        );
    }
}
