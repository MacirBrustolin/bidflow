package com.bidflow.bid.application.service;

import com.bidflow.bid.application.dto.PlaceBidCommand;
import com.bidflow.bid.application.dto.PlaceBidResult;
import com.bidflow.bid.application.port.in.PlaceBidUseCase;
import com.bidflow.bid.application.port.out.AuctionPort;
import com.bidflow.bid.application.port.out.BidRateLimitPort;
import com.bidflow.bid.application.port.out.BidRepositoryPort;
import com.bidflow.bid.application.port.out.ProxyBidRepositoryPort;
import com.bidflow.bid.application.port.out.TransactionPort;
import com.bidflow.bid.domain.exception.BidRejectedException;
import com.bidflow.bid.domain.exception.InvalidMaxBidException;
import com.bidflow.bid.domain.model.Bid;
import com.bidflow.bid.domain.model.ProxyBid;

import java.util.Optional;

public class PlaceBidService implements PlaceBidUseCase {

    private final AuctionPort auctions;
    private final BidRepositoryPort bids;
    private final ProxyBidRepositoryPort proxyBids;
    private final BidRateLimitPort rateLimit;
    private final BidRecorder recorder;
    private final ProxyBidResolver proxyBidResolver;
    private final TransactionPort transaction;

    public PlaceBidService(
            AuctionPort auctions,
            BidRepositoryPort bids,
            ProxyBidRepositoryPort proxyBids,
            BidRateLimitPort rateLimit,
            BidRecorder recorder,
            ProxyBidResolver proxyBidResolver,
            TransactionPort transaction
    ) {
        this.auctions = auctions;
        this.bids = bids;
        this.proxyBids = proxyBids;
        this.rateLimit = rateLimit;
        this.recorder = recorder;
        this.proxyBidResolver = proxyBidResolver;
        this.transaction = transaction;
    }

    @Override
    public PlaceBidResult place(PlaceBidCommand command) {
        return transaction.inTransaction(() -> findPrevious(command)
                .map(bid -> new PlaceBidResult(bid, true))
                .orElseGet(() -> new PlaceBidResult(placeNew(command), false)));
    }

    private Optional<Bid> findPrevious(PlaceBidCommand command) {
        if (!command.hasIdempotencyKey()) {
            return Optional.empty();
        }
        var previous = bids.findByIdempotencyKey(command.bidderId(), command.idempotencyKey());
        if (previous.isPresent() && !previous.get().auctionId().equals(command.auctionId())) {
            throw new BidRejectedException("Idempotency-Key was already used for a different auction");
        }
        return previous;
    }

    private Bid placeNew(PlaceBidCommand command) {
        var auction = auctions.getAuction(command.auctionId());
        auction.requireLive();
        if (command.maxAmount() != null && command.maxAmount().compareTo(command.amount()) < 0) {
            throw new InvalidMaxBidException("Max bid must be at least your bid amount");
        }
        auction.requireMinimum(command.amount());
        rateLimit.check(command.bidderId());

        var bid = Bid.placedBy(
                command.bidderId(), command.bidderUsername(), command.auctionId(), command.amount());
        recorder.record(bid, auction);
        if (command.maxAmount() != null) {
            proxyBids.save(new ProxyBid(command.auctionId(), command.bidderId(), command.maxAmount()));
        }
        if (command.hasIdempotencyKey()) {
            bids.saveIdempotencyKey(command.bidderId(), command.idempotencyKey(), bid.id());
        }

        proxyBidResolver.resolve(command.auctionId());
        return bid;
    }
}
