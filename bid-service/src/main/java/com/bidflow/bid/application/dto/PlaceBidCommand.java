package com.bidflow.bid.application.dto;

import java.math.BigDecimal;
import java.util.UUID;

/** {@code maxAmount} e {@code idempotencyKey} são opcionais. */
public record PlaceBidCommand(
        UUID auctionId,
        String bidderId,
        String bidderUsername,
        BigDecimal amount,
        BigDecimal maxAmount,
        String idempotencyKey
) {

    public boolean hasIdempotencyKey() {
        return idempotencyKey != null && !idempotencyKey.isBlank();
    }
}
