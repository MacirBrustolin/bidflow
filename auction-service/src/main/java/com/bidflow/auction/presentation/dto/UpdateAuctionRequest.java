package com.bidflow.auction.presentation.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;

public record UpdateAuctionRequest(
        @Size(max = 200) String title,
        @Size(max = 2000) String description,
        @DecimalMin(value = "0.01", message = "Starting price must be at least 0.01")
        BigDecimal startingPrice,
        @DecimalMin("0.01") BigDecimal minBidIncrement,
        @DecimalMin("0.01") BigDecimal reservePrice,
        @Future(message = "endsAt must be in the future") Instant endsAt
) {
}
