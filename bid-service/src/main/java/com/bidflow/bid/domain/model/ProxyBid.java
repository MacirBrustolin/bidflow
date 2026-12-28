package com.bidflow.bid.domain.model;

import java.math.BigDecimal;
import java.util.UUID;

/** O valor máximo que alguém aceita pagar. O sistema cobre os outros lances por essa pessoa até chegar nele. */
public record ProxyBid(UUID auctionId, String bidderId, BigDecimal maxAmount) {

    public boolean canPay(BigDecimal amount) {
        return maxAmount.compareTo(amount) >= 0;
    }
}
