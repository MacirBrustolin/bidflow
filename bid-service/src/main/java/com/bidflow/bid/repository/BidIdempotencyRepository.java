package com.bidflow.bid.repository;

import com.bidflow.bid.domain.BidIdempotency;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface BidIdempotencyRepository extends JpaRepository<BidIdempotency, UUID> {

    Optional<BidIdempotency> findByBidderIdAndIdempotencyKey(String bidderId, String idempotencyKey);
}
