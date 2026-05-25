package com.bidflow.bid.repository;

import com.bidflow.bid.domain.ProxyBid;
import com.bidflow.bid.domain.ProxyBidId;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProxyBidRepository extends JpaRepository<ProxyBid, ProxyBidId> {

    Optional<ProxyBid> findByAuctionIdAndBidderId(UUID auctionId, String bidderId);

    List<ProxyBid> findByAuctionIdOrderByMaxAmountDesc(UUID auctionId);
}
