package com.bidflow.auction.service;

import com.bidflow.auction.domain.entity.WatchlistEntry;
import com.bidflow.auction.repository.AuctionRepository;
import com.bidflow.auction.repository.WatchlistRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Collections;
import java.util.Set;
import java.util.UUID;

@Service
public class WatchlistService {

    private final WatchlistRepository watchlistRepository;
    private final AuctionRepository auctionRepository;

    public WatchlistService(WatchlistRepository watchlistRepository, AuctionRepository auctionRepository) {
        this.watchlistRepository = watchlistRepository;
        this.auctionRepository = auctionRepository;
    }

    @Transactional
    public void add(String userId, UUID auctionId) {
        auctionRepository.findById(auctionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Auction not found"));
        if (!watchlistRepository.existsByUserIdAndAuctionId(userId, auctionId)) {
            watchlistRepository.save(new WatchlistEntry(userId, auctionId));
        }
    }

    @Transactional
    public void remove(String userId, UUID auctionId) {
        watchlistRepository.deleteByUserIdAndAuctionId(userId, auctionId);
    }

    @Transactional(readOnly = true)
    public boolean isWatched(String userId, UUID auctionId) {
        return watchlistRepository.existsByUserIdAndAuctionId(userId, auctionId);
    }

    @Transactional(readOnly = true)
    public Set<UUID> watchedAmong(String userId, Set<UUID> auctionIds) {
        if (auctionIds == null || auctionIds.isEmpty()) {
            return Collections.emptySet();
        }
        return watchlistRepository.findWatchedAuctionIds(userId, auctionIds);
    }
}
