package com.bidflow.bid.infrastructure.persistence;

import com.bidflow.bid.domain.model.BidStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BidJpaRepository extends JpaRepository<BidJpaEntity, UUID> {

    Page<BidJpaEntity> findByAuctionIdAndStatusOrderByPlacedAtDesc(UUID auctionId, BidStatus status, Pageable pageable);

    Optional<BidJpaEntity> findTopByAuctionIdAndStatusOrderByAmountDescPlacedAtDesc(UUID auctionId, BidStatus status);

    List<BidJpaEntity> findTop50ByStatusAndPlacedAtBeforeOrderByPlacedAt(BidStatus status, Instant limit);

    /** A condição no WHERE faz só uma das tentativas simultâneas valer: a segunda não altera nenhuma linha. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE BidJpaEntity b SET b.status = :status, b.rejectionReason = :reason
            WHERE b.id = :id AND b.status = com.bidflow.bid.domain.model.BidStatus.PENDING
            """)
    int finish(UUID id, BidStatus status, String reason);
}
