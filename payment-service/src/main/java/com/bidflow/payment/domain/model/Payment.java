package com.bidflow.payment.domain.model;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public class Payment {

    static final Duration PROCESSING_TIMEOUT = Duration.ofMinutes(1);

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
    private int attempt;
    private Instant processingStartedAt;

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
            Instant completedAt,
            int attempt,
            Instant processingStartedAt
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
        this.attempt = attempt;
        this.processingStartedAt = processingStartedAt;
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
                null,
                0,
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
            Instant completedAt,
            int attempt,
            Instant processingStartedAt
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
                completedAt,
                attempt,
                processingStartedAt
        );
    }

    /**
     * Reserva o pagamento para uma cobrança. Quem não conseguir a reserva não pode cobrar.
     * <p>
     * Uma cobrança sem resposta há mais de {@link #PROCESSING_TIMEOUT} pode ser refeita, porque o serviço pode ter
     * parado no meio. O resultado dela é desconhecido, então a tentativa é a mesma e a chave também.
     */
    public void beginProcessing(Instant now) {
        switch (status) {
            case INITIATED, FAILED -> attempt++;
            case PROCESSING -> {
                if (processingStartedAt.plus(PROCESSING_TIMEOUT).isAfter(now)) {
                    throw new IllegalStateException("Payment is already being processed");
                }
            }
            case SUCCEEDED -> throw new IllegalStateException("Payment is already completed");
        }
        status = PaymentStatus.PROCESSING;
        processingStartedAt = now;
        completedAt = null;
    }

    /**
     * Identifica a tentativa no gateway. Repetir a cobrança com a mesma chave devolve o primeiro resultado, sem cobrar
     * de novo. Depois de uma recusa a tentativa é outra, e a chave muda.
     */
    public String chargeKey() {
        return id + "-" + attempt;
    }

    /**
     * Se o resultado desta tentativa ainda é esperado, ou se outra chamada já o gravou.
     */
    public boolean isAwaitingResultOf(String chargeKey) {
        return status == PaymentStatus.PROCESSING && chargeKey().equals(chargeKey);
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

    public int getAttempt() {
        return attempt;
    }

    public Instant getProcessingStartedAt() {
        return processingStartedAt;
    }
}
