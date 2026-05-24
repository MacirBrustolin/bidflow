package com.bidflow.auction.web.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record UpdateAuctionRequest(
        @Size(max = 200) String title,
        @Size(max = 2000) String description,
        @DecimalMin(value = "0.01", message = "Starting price must be at least 0.01")
        BigDecimal startingPrice
) {
}
