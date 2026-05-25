package com.bidflow.auction.presentation.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.Instant;

public record CreateAuctionRequest(
        @NotBlank String title,
        String description,
        @NotNull @DecimalMin("0.01") BigDecimal startingPrice,
        @DecimalMin("0.01") BigDecimal minBidIncrement,
        @DecimalMin("0.01") BigDecimal reservePrice,
        @Future(message = "endsAt must be in the future") Instant endsAt
) {
}
