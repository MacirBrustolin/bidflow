package com.bidflow.payment.infrastructure.web.dto;

import com.bidflow.payment.application.dto.PaymentView;
import com.bidflow.payment.domain.model.PaymentStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PaymentResponse(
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

    public static PaymentResponse from(PaymentView view) {
        return new PaymentResponse(
                view.id(),
                view.orderId(),
                view.auctionId(),
                view.buyerId(),
                view.sellerId(),
                view.amount(),
                view.status(),
                view.gatewayReference(),
                view.createdAt(),
                view.completedAt()
        );
    }
}
