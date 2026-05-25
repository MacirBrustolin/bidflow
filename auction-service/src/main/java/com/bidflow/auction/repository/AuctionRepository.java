package com.bidflow.auction.repository;

import com.bidflow.auction.domain.entity.Auction;
import com.bidflow.auction.domain.enums.AuctionStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface AuctionRepository extends JpaRepository<Auction, UUID>, JpaSpecificationExecutor<Auction> {

    List<Auction> findByStatus(AuctionStatus status);

    Page<Auction> findByStatus(AuctionStatus status, Pageable pageable);

    List<Auction> findBySellerId(String sellerId);

    Page<Auction> findBySellerId(String sellerId, Pageable pageable);

    List<Auction> findByStatusAndEndsAtBefore(AuctionStatus status, Instant endsAt);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE Auction a
            SET a.currentPrice = :amount,
                a.leadingBidderId = :bidderId
            WHERE a.id = :auctionId
              AND a.status = :status
              AND a.currentPrice < :amount
            """)
    int updatePriceIfHigher(
            @Param("auctionId") UUID auctionId,
            @Param("amount") BigDecimal amount,
            @Param("bidderId") String bidderId,
            @Param("status") AuctionStatus status
    );
}
