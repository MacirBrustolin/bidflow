package com.bidflow.auction.repository;

import com.bidflow.auction.domain.entity.WatchlistEntry;
import com.bidflow.auction.domain.entity.WatchlistEntryId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Set;
import java.util.UUID;

public interface WatchlistRepository extends JpaRepository<WatchlistEntry, WatchlistEntryId> {

    boolean existsByUserIdAndAuctionId(String userId, UUID auctionId);

    void deleteByUserIdAndAuctionId(String userId, UUID auctionId);

    @Query("SELECT w.auctionId FROM WatchlistEntry w WHERE w.userId = :userId AND w.auctionId IN :auctionIds")
    Set<UUID> findWatchedAuctionIds(@Param("userId") String userId, @Param("auctionIds") Set<UUID> auctionIds);
}
