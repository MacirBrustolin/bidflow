package com.bidflow.payment.infrastructure.persistence;

import com.bidflow.payment.domain.model.Money;
import com.bidflow.payment.domain.model.Payment;

final class PaymentPersistenceMapper {

    private PaymentPersistenceMapper() {
    }

    static PaymentJpaEntity toEntity(Payment payment) {
        var entity = new PaymentJpaEntity();
        entity.setId(payment.getId());
        entity.setOrderId(payment.getOrderId());
        entity.setAuctionId(payment.getAuctionId());
        entity.setBuyerId(payment.getBuyerId());
        entity.setSellerId(payment.getSellerId());
        entity.setAmount(payment.getAmount().amount());
        entity.setStatus(payment.getStatus());
        entity.setGatewayReference(payment.getGatewayReference());
        entity.setCreatedAt(payment.getCreatedAt());
        entity.setCompletedAt(payment.getCompletedAt());
        entity.setAttempt(payment.getAttempt());
        entity.setProcessingStartedAt(payment.getProcessingStartedAt());
        return entity;
    }

    static Payment toDomain(PaymentJpaEntity entity) {
        return Payment.restore(
                entity.getId(),
                entity.getOrderId(),
                entity.getAuctionId(),
                entity.getBuyerId(),
                entity.getSellerId(),
                Money.of(entity.getAmount()),
                entity.getStatus(),
                entity.getGatewayReference(),
                entity.getCreatedAt(),
                entity.getCompletedAt(),
                entity.getAttempt(),
                entity.getProcessingStartedAt()
        );
    }
}
