package com.bidflow.bid.domain.model;

import com.bidflow.bid.domain.exception.BidRejectedException;
import com.bidflow.bid.domain.exception.SellerCannotBidException;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * O leilão como o bid-service precisa dele. O dono desses dados é o auction-service, e esta é uma cópia do momento da
 * consulta: pode já ter mudado quando o lance for enviado.
 */
public record Auction(
        UUID id,
        String sellerId,
        String title,
        String status,
        BigDecimal currentPrice,
        BigDecimal minBidIncrement,
        String leadingBidderId,
        String leadingBidderUsername
) {

    public boolean isLive() {
        return "LIVE".equals(status);
    }

    public boolean hasEnded() {
        return "ENDED".equals(status);
    }

    public BigDecimal increment() {
        return minBidIncrement != null ? minBidIncrement : BigDecimal.ONE;
    }

    public BigDecimal minimumNextBid() {
        return currentPrice.add(increment());
    }

    public void requireLive() {
        if (!isLive()) {
            throw new BidRejectedException("Auction is not live");
        }
    }

    public void requireAnotherSeller(String bidderId) {
        if (bidderId.equals(sellerId)) {
            throw new SellerCannotBidException("Seller cannot bid on own auction");
        }
    }

    public void requireMinimum(BigDecimal amount) {
        if (amount.compareTo(minimumNextBid()) < 0) {
            throw new BidRejectedException("Bid must be at least " + minimumNextBid());
        }
    }
}
