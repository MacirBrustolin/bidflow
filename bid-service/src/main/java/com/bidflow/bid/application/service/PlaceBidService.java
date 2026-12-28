package com.bidflow.bid.application.service;

import com.bidflow.bid.application.dto.PlaceBidCommand;
import com.bidflow.bid.application.dto.PlaceBidResult;
import com.bidflow.bid.application.port.in.PlaceBidUseCase;
import com.bidflow.bid.application.port.out.AuctionPort;
import com.bidflow.bid.application.port.out.BidRateLimitPort;
import com.bidflow.bid.application.port.out.BidRepositoryPort;
import com.bidflow.bid.application.port.out.TransactionPort;
import com.bidflow.bid.domain.exception.BidRejectedException;
import com.bidflow.bid.domain.exception.InvalidMaxBidException;
import com.bidflow.bid.domain.model.Bid;
import com.bidflow.bid.domain.model.BidStatus;

import java.util.Optional;

public class PlaceBidService implements PlaceBidUseCase {

    private final AuctionPort auctions;
    private final BidRepositoryPort bids;
    private final BidRateLimitPort rateLimit;
    private final BidSaga saga;
    private final ProxyBidResolver proxyBidResolver;
    private final TransactionPort transaction;

    public PlaceBidService(
            AuctionPort auctions,
            BidRepositoryPort bids,
            BidRateLimitPort rateLimit,
            BidSaga saga,
            ProxyBidResolver proxyBidResolver,
            TransactionPort transaction
    ) {
        this.auctions = auctions;
        this.bids = bids;
        this.rateLimit = rateLimit;
        this.saga = saga;
        this.proxyBidResolver = proxyBidResolver;
        this.transaction = transaction;
    }

    /**
     * O lance é gravado como PENDING antes de falar com o leilão. Se algo falhar depois disso, a tarefa de recuperação
     * continua daqui.
     */
    @Override
    public PlaceBidResult place(PlaceBidCommand command) {
        var previous = findPrevious(command);
        if (previous.isPresent()) {
            return new PlaceBidResult(previous.get(), true);
        }
        validate(command);

        var pending = Bid.placedBy(command.bidderId(), command.bidderUsername(), command.auctionId(),
                command.amount(), command.maxAmount());
        transaction.inTransaction(() -> reserve(pending, command));

        var bid = saga.proceed(pending);
        if (bid.status() == BidStatus.REJECTED) {
            throw new BidRejectedException(bid.rejectionReason());
        }
        if (bid.status() == BidStatus.ACCEPTED) {
            proxyBidResolver.resolve(bid.auctionId());
        }
        return new PlaceBidResult(bid, false);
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

    /** Recusa logo o que já se sabe que não serve. Quem decide de verdade é o leilão, que pode ter mudado. */
    private void validate(PlaceBidCommand command) {
        var auction = auctions.getAuction(command.auctionId());
        auction.requireLive();
        if (command.maxAmount() != null && command.maxAmount().compareTo(command.amount()) < 0) {
            throw new InvalidMaxBidException("Max bid must be at least your bid amount");
        }
        auction.requireMinimum(command.amount());
        rateLimit.check(command.bidderId());
        auction.requireAnotherSeller(command.bidderId());
    }

    private Bid reserve(Bid pending, PlaceBidCommand command) {
        bids.save(pending);
        if (command.hasIdempotencyKey()) {
            bids.saveIdempotencyKey(command.bidderId(), command.idempotencyKey(), pending.id());
        }
        return pending;
    }
}
