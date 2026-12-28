package com.bidflow.bid.infrastructure.persistence;

import com.bidflow.bid.application.dto.BidPage;
import com.bidflow.bid.application.port.out.BidRepositoryPort;
import com.bidflow.bid.domain.model.Bid;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

@Component
public class BidRepositoryAdapter implements BidRepositoryPort {

    private final BidJpaRepository bids;
    private final BidIdempotencyJpaRepository idempotencyKeys;

    public BidRepositoryAdapter(BidJpaRepository bids, BidIdempotencyJpaRepository idempotencyKeys) {
        this.bids = bids;
        this.idempotencyKeys = idempotencyKeys;
    }

    @Override
    public void save(Bid bid) {
        bids.save(BidJpaEntity.from(bid));
    }

    @Override
    public Optional<Bid> findById(UUID bidId) {
        return bids.findById(bidId).map(BidJpaEntity::toDomain);
    }

    @Override
    public Optional<Bid> findLeader(UUID auctionId) {
        return bids.findTopByAuctionIdOrderByAmountDescPlacedAtDesc(auctionId).map(BidJpaEntity::toDomain);
    }

    @Override
    public BidPage findByAuction(UUID auctionId, int page, int size) {
        var found = bids.findByAuctionIdOrderByPlacedAtDesc(auctionId, PageRequest.of(page, size))
                .map(BidJpaEntity::toDomain);
        return new BidPage(
                found.getContent(), found.getNumber(), found.getSize(), found.getTotalElements(), found.getTotalPages());
    }

    @Override
    public void saveIdempotencyKey(String bidderId, String idempotencyKey, UUID bidId) {
        idempotencyKeys.save(new BidIdempotencyJpaEntity(bidderId, idempotencyKey, bidId));
    }

    @Override
    public Optional<Bid> findByIdempotencyKey(String bidderId, String idempotencyKey) {
        return idempotencyKeys.findByBidderIdAndIdempotencyKey(bidderId, idempotencyKey)
                .flatMap(key -> findById(key.getBidId()));
    }
}
