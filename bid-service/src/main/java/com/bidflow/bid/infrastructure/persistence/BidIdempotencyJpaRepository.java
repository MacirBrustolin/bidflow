package com.bidflow.bid.infrastructure.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface BidIdempotencyJpaRepository extends JpaRepository<BidIdempotencyJpaEntity, UUID> {

    Optional<BidIdempotencyJpaEntity> findByBidderIdAndIdempotencyKey(String bidderId, String idempotencyKey);

    void deleteByBidId(UUID bidId);
}
