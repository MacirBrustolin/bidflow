package com.bidflow.bid.infrastructure.persistence;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

public class ProxyBidId implements Serializable {

    private UUID auctionId;
    private String bidderId;

    public ProxyBidId() {
    }

    public ProxyBidId(UUID auctionId, String bidderId) {
        this.auctionId = auctionId;
        this.bidderId = bidderId;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof ProxyBidId that)) {
            return false;
        }
        return Objects.equals(auctionId, that.auctionId) && Objects.equals(bidderId, that.bidderId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(auctionId, bidderId);
    }
}
