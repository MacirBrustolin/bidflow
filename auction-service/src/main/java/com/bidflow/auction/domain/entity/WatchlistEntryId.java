package com.bidflow.auction.domain.entity;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

public class WatchlistEntryId implements Serializable {

    private String userId;
    private UUID auctionId;

    public WatchlistEntryId() {
    }

    public WatchlistEntryId(String userId, UUID auctionId) {
        this.userId = userId;
        this.auctionId = auctionId;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof WatchlistEntryId that)) {
            return false;
        }
        return Objects.equals(userId, that.userId) && Objects.equals(auctionId, that.auctionId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(userId, auctionId);
    }
}
