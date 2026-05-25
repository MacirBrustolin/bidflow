package com.bidflow.payment.domain.model;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public class Payment {

    private final UUID id;
    private final UUID orderId;
    private final UUID auctionId;
    private final String buyerId;
    private final String sellerId;
    private final Money amount;
    private PaymentStatus status;
    private String gatewayReference;
    private final Instant createdAt;
    private Instant completedAt;

    private Payment(
            UUID id,
            UUID orderId,
            UUID auctionId,
            String buyerId,
            String sellerId,
            Money amount,
            PaymentStatus status,
            String gatewayReference,
            Instant createdAt,
            Instant completedAt
    ) {
        this.id = Objects.requireNonNull(id);
        this.orderId = Objects.requireNonNull(orderId);
        this.auctionId = Objects.requireNonNull(auctionId);
        this.buyerId = Objects.requireNonNull(buyerId);
        this.sellerId = Objects.requireNonNull(sellerId);
        this.amount = Objects.requireNonNull(amount);
        this.status = Objects.requireNonNull(status);
        this.gatewayReference = gatewayReference;
        this.createdAt = Objects.requireNonNull(createdAt);
        this.completedAt = completedAt;
    }

    public static Payment createForOrder(
            UUID id,
            UUID orderId,
            UUID auctionId,
            String buyerId,
            String sellerId,
            Money amount,
            Instant createdAt
    ) {
        return new Payment(
                id,
                orderId,
                auctionId,
                buyerId,
                sellerId,
                amount,
                PaymentStatus.INITIATED,
                null,
                createdAt,
                null
        );
    }

    public static Payment restore(
            UUID id,
            UUID orderId,
            UUID auctionId,
            String buyerId,
            String sellerId,
            Money amount,
            PaymentStatus status,
            String gatewayReference,
            Instant createdAt,
            Instant completedAt
    ) {
        return new Payment(
                id,
                orderId,
                auctionId,
                buyerId,
                sellerId,
                amount,
                status,
                gatewayReference,
                createdAt,
                completedAt
        );
    }

    public void beginProcessing() {
        if (status != PaymentStatus.INITIATED) {
            throw new IllegalStateException("Payment is not awaiting confirmation");
        }
        status = PaymentStatus.PROCESSING;
    }

    public void markSucceeded(String gatewayReference, Instant completedAt) {
        if (status != PaymentStatus.PROCESSING) {
            throw new IllegalStateException("Payment is not processing");
        }
        this.gatewayReference = Objects.requireNonNull(gatewayReference);
        status = PaymentStatus.SUCCEEDED;
        this.completedAt = Objects.requireNonNull(completedAt);
    }

    public void markFailed(Instant completedAt) {
        if (status != PaymentStatus.PROCESSING) {
            throw new IllegalStateException("Payment is not processing");
        }
        status = PaymentStatus.FAILED;
        this.completedAt = Objects.requireNonNull(completedAt);
    }

    public boolean isOwnedByBuyer(String userId) {
        return buyerId.equals(userId);
    }

    public UUID getId() {
        return id;
    }

    public UUID getOrderId() {
        return orderId;
    }

    public UUID getAuctionId() {
        return auctionId;
    }

    public String getBuyerId() {
        return buyerId;
    }

    public String getSellerId() {
        return sellerId;
    }

    public Money getAmount() {
        return amount;
    }

    public PaymentStatus getStatus() {
        return status;
    }

    public String getGatewayReference() {
        return gatewayReference;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }
}
