package com.bidflow.bid.service;

import com.bidflow.bid.client.AuctionClient;
import com.bidflow.bid.domain.Bid;
import com.bidflow.bid.domain.BidIdempotency;
import com.bidflow.bid.domain.ProxyBid;
import com.bidflow.bid.messaging.BidEventPublisher;
import com.bidflow.bid.ratelimit.BidRateLimiter;
import com.bidflow.bid.repository.BidIdempotencyRepository;
import com.bidflow.bid.repository.BidRepository;
import com.bidflow.bid.repository.ProxyBidRepository;
import com.bidflow.bid.web.dto.PlaceBidRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class BidService {

    private final BidRepository bidRepository;
    private final BidIdempotencyRepository idempotencyRepository;
    private final ProxyBidRepository proxyBidRepository;
    private final AuctionClient auctionClient;
    private final BidEventPublisher eventPublisher;
    private final BidRateLimiter bidRateLimiter;
    private final ProxyBidResolver proxyBidResolver;

    public BidService(
            BidRepository bidRepository,
            BidIdempotencyRepository idempotencyRepository,
            ProxyBidRepository proxyBidRepository,
            AuctionClient auctionClient,
            BidEventPublisher eventPublisher,
            BidRateLimiter bidRateLimiter,
            @Lazy ProxyBidResolver proxyBidResolver
    ) {
        this.bidRepository = bidRepository;
        this.idempotencyRepository = idempotencyRepository;
        this.proxyBidRepository = proxyBidRepository;
        this.auctionClient = auctionClient;
        this.eventPublisher = eventPublisher;
        this.bidRateLimiter = bidRateLimiter;
        this.proxyBidResolver = proxyBidResolver;
    }

    @Transactional(readOnly = true)
    public List<Bid> listByAuction(UUID auctionId) {
        return bidRepository.findByAuctionIdOrderByPlacedAtDesc(auctionId);
    }

    @Transactional(readOnly = true)
    public Page<Bid> listByAuctionPaged(UUID auctionId, Pageable pageable) {
        return bidRepository.findByAuctionIdOrderByPlacedAtDesc(auctionId, pageable);
    }

    @Transactional(readOnly = true)
    public List<Bid> listPublicForEndedAuction(UUID auctionId) {
        assertPublicEnded(auctionId);
        return listByAuction(auctionId);
    }

    @Transactional(readOnly = true)
    public Page<Bid> listPublicForEndedAuctionPaged(UUID auctionId, Pageable pageable) {
        assertPublicEnded(auctionId);
        return listByAuctionPaged(auctionId, pageable);
    }

    @Transactional(readOnly = true)
    public Optional<ProxyBid> findProxyBid(UUID auctionId, String bidderId) {
        return proxyBidRepository.findByAuctionIdAndBidderId(auctionId, bidderId);
    }

    private void assertPublicEnded(UUID auctionId) {
        var snapshot = auctionClient.getPublicEnded(auctionId);
        if (!"ENDED".equals(snapshot.status())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Bid history is only public for ended auctions");
        }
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

        var snapshot = auctionClient.getAuction(request.auctionId(), authorizationHeader);
        if (!"LIVE".equals(snapshot.status())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Auction is not live");
        }
        if (request.maxAmount() != null && request.maxAmount().compareTo(request.amount()) < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Max bid must be at least your bid amount");
        }
        var minNext = snapshot.minimumNextBid();
        if (request.amount().compareTo(minNext) < 0) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Bid must be at least " + minNext
            );
        }

        bidRateLimiter.check(bidderId);
        var previousLeaderId = snapshot.leadingBidderId();
        var previousLeaderUsername = snapshot.leadingBidderUsername();
        var username = claimString(jwt, "preferred_username");
        var email = claimString(jwt, "email");

        auctionClient.acceptBid(request.auctionId(), request.amount(), authorizationHeader);

        if (request.maxAmount() != null) {
            upsertProxyBid(request.auctionId(), bidderId, request.maxAmount());
        }

        var bid = bidRepository.save(
                new Bid(request.auctionId(), bidderId, request.amount(), username, false)
        );
        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            idempotencyRepository.save(new BidIdempotency(bidderId, idempotencyKey, bid.getId()));
        }
        eventPublisher.publish(bid, previousLeaderId, previousLeaderUsername, snapshot.title(), email);

        proxyBidResolver.resolve(request.auctionId());

        return new PlaceBidResult(bid, false);
    }

    @Transactional
    public Bid placeSystemBid(
            UUID auctionId,
            String bidderId,
            BigDecimal amount,
            String auctionTitle,
            String previousLeaderId,
            String previousLeaderUsername
    ) {
        auctionClient.acceptBidSystem(auctionId, amount, bidderId);
        var bid = bidRepository.save(new Bid(auctionId, bidderId, amount, null, true));
        eventPublisher.publish(bid, previousLeaderId, previousLeaderUsername, auctionTitle, null);
        return bid;
    }

    private void upsertProxyBid(UUID auctionId, String bidderId, BigDecimal maxAmount) {
        var existing = proxyBidRepository.findByAuctionIdAndBidderId(auctionId, bidderId);
        if (existing.isPresent()) {
            existing.get().setMaxAmount(maxAmount);
            proxyBidRepository.save(existing.get());
        } else {
            proxyBidRepository.save(new ProxyBid(auctionId, bidderId, maxAmount));
        }
    }

    private static String claimString(Jwt jwt, String claim) {
        var value = jwt.getClaim(claim);
        return value != null ? value.toString() : null;
    }
}
