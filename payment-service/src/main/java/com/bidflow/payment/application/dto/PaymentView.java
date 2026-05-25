package com.bidflow.payment.application.dto;

import com.bidflow.payment.domain.model.Payment;
import com.bidflow.payment.domain.model.PaymentStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PaymentView(
        UUID id,
        UUID orderId,
        UUID auctionId,
        String buyerId,
        String sellerId,
        BigDecimal amount,
        PaymentStatus status,
        String gatewayReference,
        Instant createdAt,
        Instant completedAt
) {

    public static PaymentView from(Payment payment) {
        return new PaymentView(
                payment.getId(),
                payment.getOrderId(),
                payment.getAuctionId(),
                payment.getBuyerId(),
                payment.getSellerId(),
                payment.getAmount().amount(),
                payment.getStatus(),
                payment.getGatewayReference(),
                payment.getCreatedAt(),
                payment.getCompletedAt()
        );
    }
}
