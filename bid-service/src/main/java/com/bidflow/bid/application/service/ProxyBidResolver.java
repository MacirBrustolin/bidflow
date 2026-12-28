package com.bidflow.bid.application.service;

import com.bidflow.bid.application.port.out.AuctionPort;
import com.bidflow.bid.application.port.out.ProxyBidRepositoryPort;
import com.bidflow.bid.domain.model.Bid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.UUID;

/** Depois de um lance, responde por quem definiu um valor máximo, até ninguém mais poder cobrir. */
public class ProxyBidResolver {

    private static final Logger log = LoggerFactory.getLogger(ProxyBidResolver.class);
    private static final int MAX_ROUNDS = 25;

    private final AuctionPort auctions;
    private final ProxyBidRepositoryPort proxyBids;
    private final BidRecorder recorder;

    public ProxyBidResolver(AuctionPort auctions, ProxyBidRepositoryPort proxyBids, BidRecorder recorder) {
        this.auctions = auctions;
        this.proxyBids = proxyBids;
        this.recorder = recorder;
    }

    void resolve(UUID auctionId) {
        for (int round = 0; round < MAX_ROUNDS; round++) {
            var auction = auctions.getAuction(auctionId);
            if (!auction.isLive() || auction.leadingBidderId() == null) {
                return;
            }
            var minimum = auction.minimumNextBid();
            var challenger = proxyBids.findByAuctionHighestFirst(auctionId).stream()
                    .filter(proxy -> !proxy.bidderId().equals(auction.leadingBidderId()))
                    .filter(proxy -> proxy.canPay(minimum))
                    .findFirst();
            if (challenger.isEmpty()) {
                return;
            }
            try {
                recorder.record(Bid.automatic(challenger.get(), minimum), auction);
            } catch (Exception ex) {
                // O lance automático não vingou, mas o da pessoa já foi aceito pelo leilão e precisa ser gravado
                log.warn("Proxy auto-bid stopped for auction {}: {}", auctionId, ex.getMessage());
                return;
            }
        }
        log.warn("Proxy resolution hit max rounds for auction {}", auctionId);
    }
}
