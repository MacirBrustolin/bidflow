package com.bidflow.bid.domain.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** O valor máximo que alguém aceita pagar. O sistema cobre os outros lances por essa pessoa até chegar nele. */
public record ProxyBid(UUID auctionId, String bidderId, BigDecimal maxAmount, Instant setAt) {

    /** A pessoa define o valor máximo junto com um lance. */
    public static ProxyBid from(Bid bid) {
        return new ProxyBid(bid.auctionId(), bid.bidderId(), bid.maxAmount(), bid.placedAt());
    }

    public boolean canPay(BigDecimal amount) {
        return maxAmount.compareTo(amount) >= 0;
    }

    public boolean isNewerThan(ProxyBid other) {
        return setAt.isAfter(other.setAt);
    }
}
