package com.bidflow.bid.service;

import com.bidflow.bid.client.AuctionClient;
import com.bidflow.bid.repository.ProxyBidRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class ProxyBidResolver {

    private static final Logger log = LoggerFactory.getLogger(ProxyBidResolver.class);
    private static final int MAX_ROUNDS = 25;

    private final AuctionClient auctionClient;
    private final ProxyBidRepository proxyBidRepository;
    private final BidService bidService;

    public ProxyBidResolver(
            AuctionClient auctionClient,
            ProxyBidRepository proxyBidRepository,
            BidService bidService
    ) {
        this.auctionClient = auctionClient;
        this.proxyBidRepository = proxyBidRepository;
        this.bidService = bidService;
    }

    public void resolve(UUID auctionId) {
        for (int round = 0; round < MAX_ROUNDS; round++) {
            var snapshot = auctionClient.getAuctionSystem(auctionId);
            if (!"LIVE".equals(snapshot.status())) {
                return;
            }
            var leaderId = snapshot.leadingBidderId();
            if (leaderId == null) {
                return;
            }
            var minNext = snapshot.minimumNextBid();
            var proxy = proxyBidRepository.findByAuctionIdOrderByMaxAmountDesc(auctionId).stream()
                    .filter(p -> !p.getBidderId().equals(leaderId))
                    .filter(p -> p.getMaxAmount().compareTo(minNext) >= 0)
                    .findFirst();
            if (proxy.isEmpty()) {
                return;
            }
            var counterAmount = proxy.get().getMaxAmount().min(minNext);
            try {
                bidService.placeSystemBid(
                        auctionId,
                        proxy.get().getBidderId(),
                        counterAmount,
                        snapshot.title(),
                        leaderId,
                        snapshot.leadingBidderUsername()
                );
            } catch (Exception ex) {
                log.warn("Proxy auto-bid stopped for auction {}: {}", auctionId, ex.getMessage());
                return;
            }
        }
        log.warn("Proxy resolution hit max rounds for auction {}", auctionId);
    }
}
