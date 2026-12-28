package com.bidflow.bid.infrastructure.persistence;

import com.bidflow.bid.application.dto.BidPage;
import com.bidflow.bid.application.port.out.BidRepositoryPort;
import com.bidflow.bid.domain.model.Bid;
import com.bidflow.bid.domain.model.BidStatus;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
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
    public boolean finish(Bid bid) {
        return bids.finish(bid.id(), bid.status(), bid.rejectionReason()) == 1;
    }

    @Override
    public List<Bid> findPendingPlacedBefore(Instant limit) {
        return bids.findTop50ByStatusAndPlacedAtBeforeOrderByPlacedAt(BidStatus.PENDING, limit).stream()
                .map(BidJpaEntity::toDomain)
                .toList();
    }

    @Override
    public Optional<Bid> findById(UUID bidId) {
        return bids.findById(bidId).map(BidJpaEntity::toDomain);
    }

    @Override
    public Optional<Bid> findLeader(UUID auctionId) {
        return bids.findTopByAuctionIdAndStatusOrderByAmountDescPlacedAtDesc(auctionId, BidStatus.ACCEPTED)
                .map(BidJpaEntity::toDomain);
    }

    @Override
    public BidPage findByAuction(UUID auctionId, int page, int size) {
        var found = bids.findByAuctionIdAndStatusOrderByPlacedAtDesc(
                        auctionId, BidStatus.ACCEPTED, PageRequest.of(page, size))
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

    @Override
    public void releaseIdempotencyKey(UUID bidId) {
        idempotencyKeys.deleteByBidId(bidId);
    }
}
