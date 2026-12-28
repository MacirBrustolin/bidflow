package com.bidflow.bid.application.service;

import com.bidflow.bid.application.port.out.AuctionPort;
import com.bidflow.bid.application.port.out.BidRepositoryPort;
import com.bidflow.bid.application.port.out.ProxyBidRepositoryPort;
import com.bidflow.bid.domain.model.BidStatus;
import com.bidflow.bid.domain.model.ProxyDuel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.UUID;

/** Depois de um lance, responde por quem definiu um valor máximo, até ninguém mais poder cobrir. */
public class ProxyBidResolver {

    private static final Logger log = LoggerFactory.getLogger(ProxyBidResolver.class);
    /** A disputa se resolve em poucos lances. O limite só protege a requisição se muitos lances chegarem no meio dela. */
    private static final int MAX_ROUNDS = 10;

    private final AuctionPort auctions;
    private final BidRepositoryPort bids;
    private final ProxyBidRepositoryPort proxyBids;
    private final BidSaga saga;

    public ProxyBidResolver(
            AuctionPort auctions,
            BidRepositoryPort bids,
            ProxyBidRepositoryPort proxyBids,
            BidSaga saga
    ) {
        this.auctions = auctions;
        this.bids = bids;
        this.proxyBids = proxyBids;
        this.saga = saga;
    }

    /** O lance que nos trouxe aqui já foi aceito. Uma falha na disputa não pode virar um erro para quem o deu. */
    void resolve(UUID auctionId) {
        try {
            for (int round = 0; round < MAX_ROUNDS; round++) {
                if (!counterBid(auctionId)) {
                    return;
                }
            }
            log.warn("Proxy resolution hit max rounds for auction {}", auctionId);
        } catch (Exception ex) {
            log.warn("Proxy auto-bid stopped for auction {}: {}", auctionId, ex.getMessage());
        }
    }

    /** @return true se um lance automático foi aceito, e alguém ainda pode responder a ele */
    private boolean counterBid(UUID auctionId) {
        var next = ProxyDuel.nextBid(auctions.getAuction(auctionId), proxyBids.findByAuction(auctionId));
        if (next.isEmpty()) {
            return false;
        }
        bids.save(next.get());
        return saga.proceed(next.get()).status() == BidStatus.ACCEPTED;
    }
}
