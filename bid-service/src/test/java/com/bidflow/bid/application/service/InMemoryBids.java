package com.bidflow.bid.application.service;

import com.bidflow.bid.application.dto.BidPage;
import com.bidflow.bid.application.port.out.BidRepositoryPort;
import com.bidflow.bid.application.port.out.ProxyBidRepositoryPort;
import com.bidflow.bid.domain.model.Bid;
import com.bidflow.bid.domain.model.BidStatus;
import com.bidflow.bid.domain.model.ProxyBid;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Outro adaptador para as mesmas portas, no lugar do Postgres. */
class InMemoryBids implements BidRepositoryPort {

    final List<Bid> saved = new ArrayList<>();
    private final Map<String, UUID> idempotencyKeys = new HashMap<>();

    @Override
    public void save(Bid bid) {
        saved.add(bid);
    }

    @Override
    public boolean finish(Bid bid) {
        var current = findById(bid.id()).orElseThrow();
        if (current.status() != BidStatus.PENDING) {
            return false;
        }
        saved.set(saved.indexOf(current), bid);
        return true;
    }

    @Override
    public List<Bid> findPendingPlacedBefore(Instant limit) {
        return saved.stream()
                .filter(bid -> bid.status() == BidStatus.PENDING && bid.placedAt().isBefore(limit))
                .toList();
    }

    @Override
    public void releaseIdempotencyKey(UUID bidId) {
        idempotencyKeys.values().remove(bidId);
    }

    @Override
    public Optional<Bid> findById(UUID bidId) {
        return saved.stream().filter(bid -> bid.id().equals(bidId)).findFirst();
    }

    @Override
    public Optional<Bid> findLeader(UUID auctionId) {
        return saved.stream()
                .filter(bid -> bid.auctionId().equals(auctionId) && bid.status() == BidStatus.ACCEPTED)
                .max(Comparator.comparing(Bid::amount));
    }

    @Override
    public BidPage findByAuction(UUID auctionId, int page, int size) {
        var found = saved.stream().filter(bid -> bid.auctionId().equals(auctionId)).toList();
        return new BidPage(found, page, size, found.size(), 1);
    }

    @Override
    public void saveIdempotencyKey(String bidderId, String idempotencyKey, UUID bidId) {
        idempotencyKeys.put(bidderId + "/" + idempotencyKey, bidId);
    }

    @Override
    public Optional<Bid> findByIdempotencyKey(String bidderId, String idempotencyKey) {
        return Optional.ofNullable(idempotencyKeys.get(bidderId + "/" + idempotencyKey)).flatMap(this::findById);
    }

    static class ProxyBids implements ProxyBidRepositoryPort {

        private final Map<String, ProxyBid> byBidder = new HashMap<>();

        @Override
        public void save(ProxyBid proxyBid) {
            byBidder.put(proxyBid.bidderId(), proxyBid);
        }

        @Override
        public Optional<ProxyBid> find(UUID auctionId, String bidderId) {
            return Optional.ofNullable(byBidder.get(bidderId));
        }

        @Override
        public List<ProxyBid> findByAuctionHighestFirst(UUID auctionId) {
            return byBidder.values().stream()
                    .sorted(Comparator.comparing(ProxyBid::maxAmount).reversed())
                    .toList();
        }
    }
}
