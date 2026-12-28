package com.bidflow.bid.application.service;

import com.bidflow.bid.application.port.out.AuctionPort;
import com.bidflow.bid.application.port.out.BidEventPublisherPort;
import com.bidflow.bid.application.port.out.BidRepositoryPort;
import com.bidflow.bid.domain.model.Auction;
import com.bidflow.bid.domain.model.Bid;

/** O caminho comum a todo lance, dado por uma pessoa ou pelo sistema: o leilão aceita, gravamos e avisamos. */
public class BidRecorder {

    private final AuctionPort auctions;
    private final BidRepositoryPort bids;
    private final BidEventPublisherPort events;

    public BidRecorder(AuctionPort auctions, BidRepositoryPort bids, BidEventPublisherPort events) {
        this.auctions = auctions;
        this.bids = bids;
        this.events = events;
    }

    void record(Bid bid, Auction before) {
        auctions.acceptBid(bid.auctionId(), bid.amount(), bid.bidderId());
        bids.save(bid);
        events.publishPlaced(bid, before);
    }
}
