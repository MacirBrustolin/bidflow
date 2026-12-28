package com.bidflow.bid.infrastructure.web.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.UUID;

public record PlaceBidRequest(
        @NotNull UUID auctionId,
        @NotNull @DecimalMin("0.01") BigDecimal amount,
        @DecimalMin("0.01") BigDecimal maxAmount
) {
}
