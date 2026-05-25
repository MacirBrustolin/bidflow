package com.bidflow.bid.repository;

import com.bidflow.bid.domain.Bid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BidRepository extends JpaRepository<Bid, UUID> {

    List<Bid> findByAuctionIdOrderByPlacedAtDesc(UUID auctionId);

    Page<Bid> findByAuctionIdOrderByPlacedAtDesc(UUID auctionId, Pageable pageable);

    Optional<Bid> findTopByAuctionIdOrderByAmountDescPlacedAtDesc(UUID auctionId);
}
