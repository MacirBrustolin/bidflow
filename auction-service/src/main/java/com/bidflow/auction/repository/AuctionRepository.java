package com.bidflow.auction.repository;

import com.bidflow.auction.domain.Auction;
import com.bidflow.auction.domain.AuctionStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public interface AuctionRepository extends JpaRepository<Auction, UUID> {

    List<Auction> findByStatus(AuctionStatus status);

    List<Auction> findBySellerId(String sellerId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE Auction a
            SET a.currentPrice = :amount,
                a.leadingBidderId = :bidderId
            WHERE a.id = :auctionId
              AND a.status = com.bidflow.auction.domain.AuctionStatus.LIVE
              AND a.currentPrice < :amount
            """)
    int updatePriceIfHigher(
            @Param("auctionId") UUID auctionId,
            @Param("amount") BigDecimal amount,
            @Param("bidderId") String bidderId
    );
}
