package com.bidflow.bid.application.service;

import com.bidflow.bid.application.port.out.AuctionAnswer;
import com.bidflow.bid.application.port.out.AuctionPort;
import com.bidflow.bid.application.port.out.BidEventPublisherPort;
import com.bidflow.bid.application.port.out.BidRepositoryPort;
import com.bidflow.bid.application.port.out.ProxyBidRepositoryPort;
import com.bidflow.bid.application.port.out.TransactionPort;
import com.bidflow.bid.domain.exception.AuctionUnavailableException;
import com.bidflow.bid.domain.model.Bid;
import com.bidflow.bid.domain.model.ProxyBid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Leva um lance já gravado como PENDING até o fim: pergunta ao leilão e grava a resposta. Pode recomeçar de qualquer
 * ponto, porque o leilão reconhece o lance repetido e só a primeira gravação do resultado vale.
 */
public class BidSaga {

    private static final Logger log = LoggerFactory.getLogger(BidSaga.class);

    private final AuctionPort auctions;
    private final BidRepositoryPort bids;
    private final ProxyBidRepositoryPort proxyBids;
    private final BidEventPublisherPort events;
    private final TransactionPort transaction;

    public BidSaga(
            AuctionPort auctions,
            BidRepositoryPort bids,
            ProxyBidRepositoryPort proxyBids,
            BidEventPublisherPort events,
            TransactionPort transaction
    ) {
        this.auctions = auctions;
        this.bids = bids;
        this.proxyBids = proxyBids;
        this.events = events;
        this.transaction = transaction;
    }

    /** @return o lance terminado, ou o mesmo lance, ainda PENDING, se o leilão não respondeu */
    Bid proceed(Bid pending) {
        AuctionAnswer answer;
        try {
            // Fora de qualquer transação: nada no banco fica preso enquanto esperamos
            answer = auctions.acceptBid(pending);
        } catch (AuctionUnavailableException ex) {
            log.warn("Bid {} stays pending: {}", pending.id(), ex.getMessage());
            return pending;
        }
        return switch (answer) {
            case AuctionAnswer.Accepted accepted -> recordAccepted(pending.accept(), accepted);
            case AuctionAnswer.Refused refused -> recordRejected(pending.reject(refused.reason()));
        };
    }

    private Bid recordAccepted(Bid bid, AuctionAnswer.Accepted answer) {
        return transaction.inTransaction(() -> {
            if (bids.finish(bid)) {
                if (bid.maxAmount() != null) {
                    saveMaxAmount(ProxyBid.from(bid));
                }
                events.publishPlaced(bid, answer);
            }
            return bid;
        });
    }

    private Bid recordRejected(Bid bid) {
        return transaction.inTransaction(() -> {
            if (bids.finish(bid)) {
                bids.releaseIdempotencyKey(bid.id());
            }
            return bid;
        });
    }

    /** Um lance recuperado mais tarde não pode desfazer um valor máximo que a pessoa definiu depois dele. */
    private void saveMaxAmount(ProxyBid proxyBid) {
        var current = proxyBids.find(proxyBid.auctionId(), proxyBid.bidderId());
        if (current.isEmpty() || !current.get().isNewerThan(proxyBid)) {
            proxyBids.save(proxyBid);
        }
    }
}
