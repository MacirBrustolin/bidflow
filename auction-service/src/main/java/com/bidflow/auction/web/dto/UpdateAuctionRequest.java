package com.bidflow.auction.web.dto;

import java.math.BigDecimal;

public record UpdateAuctionRequest(
        String title,
        String description,
        BigDecimal startingPrice
) {
}
