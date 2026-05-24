package com.bidflow.auction.repository;

import com.bidflow.auction.domain.Auction;
import com.bidflow.auction.domain.AuctionStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AuctionRepository extends JpaRepository<Auction, UUID> {

    List<Auction> findByStatus(AuctionStatus status);

    List<Auction> findBySellerId(String sellerId);
}
