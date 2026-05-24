package com.bidflow.bid.service;

import com.bidflow.bid.client.AuctionClient;
import com.bidflow.bid.domain.Bid;
import com.bidflow.bid.domain.BidIdempotency;
import com.bidflow.bid.messaging.BidEventPublisher;
import com.bidflow.bid.repository.BidIdempotencyRepository;
import com.bidflow.bid.repository.BidRepository;
import com.bidflow.bid.web.dto.PlaceBidRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

@Service
public class BidService {

    private final BidRepository bidRepository;
    private final BidIdempotencyRepository idempotencyRepository;
    private final AuctionClient auctionClient;
    private final BidEventPublisher eventPublisher;

    public BidService(
            BidRepository bidRepository,
            BidIdempotencyRepository idempotencyRepository,
            AuctionClient auctionClient,
            BidEventPublisher eventPublisher
    ) {
        this.bidRepository = bidRepository;
        this.idempotencyRepository = idempotencyRepository;
        this.auctionClient = auctionClient;
        this.eventPublisher = eventPublisher;
    }

    @Transactional(readOnly = true)
    public List<Bid> listByAuction(UUID auctionId) {
        return bidRepository.findByAuctionIdOrderByPlacedAtDesc(auctionId);
    }

    @Transactional(readOnly = true)
    public Bid findLeader(UUID auctionId) {
        return bidRepository.findTopByAuctionIdOrderByAmountDescPlacedAtDesc(auctionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No bids for this auction"));
    }

    @Transactional(readOnly = true)
    public Bid getRequired(UUID id) {
        return bidRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Bid not found"));
    }

    @Transactional
    public PlaceBidResult place(
            PlaceBidRequest request,
            Jwt jwt,
            String authorizationHeader,
            String idempotencyKey
    ) {
        if (authorizationHeader == null || authorizationHeader.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authorization header is required");
        }

        var bidderId = jwt.getSubject();
        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            var existing = idempotencyRepository.findByBidderIdAndIdempotencyKey(bidderId, idempotencyKey);
            if (existing.isPresent()) {
                var bid = getRequired(existing.get().getBidId());
                if (!bid.getAuctionId().equals(request.auctionId())) {
                    throw new ResponseStatusException(
                            HttpStatus.CONFLICT,
                            "Idempotency-Key was already used for a different auction"
                    );
                }
                return new PlaceBidResult(bid, true);
            }
        }

        auctionClient.acceptBid(request.auctionId(), request.amount(), authorizationHeader);

        var bid = bidRepository.save(new Bid(request.auctionId(), bidderId, request.amount()));
        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            idempotencyRepository.save(new BidIdempotency(bidderId, idempotencyKey, bid.getId()));
        }
        eventPublisher.publish(bid);
        return new PlaceBidResult(bid, false);
    }
}
