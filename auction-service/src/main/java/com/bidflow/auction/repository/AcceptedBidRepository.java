package com.bidflow.auction.repository;

import com.bidflow.auction.domain.entity.AcceptedBid;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface AcceptedBidRepository extends JpaRepository<AcceptedBid, UUID> {

    Optional<AcceptedBid> findFirstByAuctionIdOrderByAmountDesc(UUID auctionId);
}
