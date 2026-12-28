package com.bidflow.bid.application.service;

import com.bidflow.bid.application.dto.BidPage;
import com.bidflow.bid.application.port.in.QueryBidsUseCase;
import com.bidflow.bid.application.port.out.AuctionPort;
import com.bidflow.bid.application.port.out.BidRepositoryPort;
import com.bidflow.bid.application.port.out.ProxyBidRepositoryPort;
import com.bidflow.bid.domain.exception.BidHistoryNotPublicException;
import com.bidflow.bid.domain.exception.BidNotFoundException;
import com.bidflow.bid.domain.model.Bid;
import com.bidflow.bid.domain.model.ProxyBid;

import java.util.Optional;
import java.util.UUID;

public class QueryBidsService implements QueryBidsUseCase {

    private final AuctionPort auctions;
    private final BidRepositoryPort bids;
    private final ProxyBidRepositoryPort proxyBids;

    public QueryBidsService(AuctionPort auctions, BidRepositoryPort bids, ProxyBidRepositoryPort proxyBids) {
        this.auctions = auctions;
        this.bids = bids;
        this.proxyBids = proxyBids;
    }

    @Override
    public Bid getById(UUID bidId) {
        return bids.findById(bidId).orElseThrow(() -> new BidNotFoundException("Bid not found"));
    }

    @Override
    public Bid getLeader(UUID auctionId) {
        return bids.findLeader(auctionId)
                .orElseThrow(() -> new BidNotFoundException("No bids for this auction"));
    }

    @Override
    public BidPage listByAuction(UUID auctionId, int page, int size) {
        return bids.findByAuction(auctionId, page, size);
    }

    @Override
    public BidPage listByEndedAuction(UUID auctionId, int page, int size) {
        if (!auctions.getPublicAuction(auctionId).hasEnded()) {
            throw new BidHistoryNotPublicException("Bid history is only public for ended auctions");
        }
        return bids.findByAuction(auctionId, page, size);
    }

    @Override
    public Optional<ProxyBid> findProxyBid(UUID auctionId, String bidderId) {
        return proxyBids.find(auctionId, bidderId);
    }
}
