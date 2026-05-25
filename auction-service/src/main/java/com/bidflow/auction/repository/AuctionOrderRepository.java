package com.bidflow.auction.repository;

import com.bidflow.auction.domain.entity.AuctionOrder;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AuctionOrderRepository extends JpaRepository<AuctionOrder, UUID> {

    Optional<AuctionOrder> findByAuctionId(UUID auctionId);

    List<AuctionOrder> findBySellerIdOrBuyerIdOrderByCreatedAtDesc(String sellerId, String buyerId);
}
