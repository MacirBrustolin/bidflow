package com.bidflow.bid.infrastructure.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ProxyBidJpaRepository extends JpaRepository<ProxyBidJpaEntity, ProxyBidId> {

    List<ProxyBidJpaEntity> findByAuctionIdOrderByMaxAmountDesc(UUID auctionId);
}
