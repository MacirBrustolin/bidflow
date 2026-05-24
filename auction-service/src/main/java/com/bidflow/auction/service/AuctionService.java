package com.bidflow.auction.service;

import com.bidflow.auction.client.BidClient;
import com.bidflow.auction.domain.Auction;
import com.bidflow.auction.domain.AuctionStatus;
import com.bidflow.auction.messaging.AuctionEventPublisher;
import com.bidflow.auction.messaging.AuctionEventType;
import com.bidflow.auction.repository.AuctionRepository;
import com.bidflow.auction.web.dto.CreateAuctionRequest;
import com.bidflow.auction.web.dto.UpdateAuctionRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Service
public class AuctionService {

    private static final Logger log = LoggerFactory.getLogger(AuctionService.class);

    private final AuctionRepository auctionRepository;
    private final AuctionEventPublisher eventPublisher;
    private final BidClient bidClient;

    public AuctionService(
            AuctionRepository auctionRepository,
            AuctionEventPublisher eventPublisher,
            BidClient bidClient
    ) {
        this.auctionRepository = auctionRepository;
        this.eventPublisher = eventPublisher;
        this.bidClient = bidClient;
    }

    @Transactional(readOnly = true)
    public List<Auction> list(AuctionStatus status, String sellerId) {
        if (status != null) {
            return auctionRepository.findByStatus(status);
        }
        if (sellerId != null) {
            return auctionRepository.findBySellerId(sellerId);
        }
        return auctionRepository.findAll();
    }

    @Transactional(readOnly = true)
    public Auction getRequired(UUID id) {
        return auctionRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Auction not found"));
    }

    @Transactional
    public Auction create(CreateAuctionRequest request, String sellerId) {
        var auction = new Auction(
                request.title(),
                request.description(),
                sellerId,
                request.startingPrice()
        );
        auction = auctionRepository.save(auction);
        eventPublisher.publish(auction, AuctionEventType.AUCTION_CREATED);
        return auction;
    }

    @Transactional
    public Auction update(UUID id, UpdateAuctionRequest request, Jwt jwt) {
        var auction = getRequired(id);
        assertCanManage(auction, jwt);
        if (auction.getStatus() != AuctionStatus.DRAFT) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only draft auctions can be edited");
        }
        if (request.title() != null) {
            auction.setTitle(request.title());
        }
        if (request.description() != null) {
            auction.setDescription(request.description());
        }
        if (request.startingPrice() != null) {
            auction.setStartingPrice(request.startingPrice());
        }
        return auctionRepository.save(auction);
    }

    @Transactional
    public Auction start(UUID id, Jwt jwt) {
        var auction = getRequired(id);
        assertCanManage(auction, jwt);
        auction.markLive();
        auction = auctionRepository.save(auction);
        eventPublisher.publish(auction, AuctionEventType.AUCTION_STARTED);
        return auction;
    }

    @Transactional
    public Auction end(UUID id, Jwt jwt, String authorizationHeader) {
        var auction = getRequired(id);
        assertCanManage(auction, jwt);
        resolveWinnerFromBids(auction, authorizationHeader);
        auction.markEnded();
        auction = auctionRepository.save(auction);
        eventPublisher.publish(auction, AuctionEventType.AUCTION_ENDED);
        return auction;
    }

    /**
     * Atomically raises the current price when the auction is live and the amount is higher.
     */
    @Transactional
    public Auction acceptBid(UUID auctionId, BigDecimal amount, String bidderId) {
        var auction = getRequired(auctionId);
        if (auction.isOwnedBy(bidderId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Seller cannot bid on own auction");
        }

        int updated = auctionRepository.updatePriceIfHigher(auctionId, amount, bidderId);
        if (updated > 0) {
            var updatedAuction = getRequired(auctionId);
            eventPublisher.publish(updatedAuction, AuctionEventType.AUCTION_PRICE_UPDATED);
            return updatedAuction;
        }

        auction = getRequired(auctionId);
        if (auction.getStatus() == AuctionStatus.ENDED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Auction has ended");
        }
        if (auction.getStatus() != AuctionStatus.LIVE) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Auction is not live");
        }
        if (amount.compareTo(auction.getCurrentPrice()) <= 0) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Bid must be higher than current price " + auction.getCurrentPrice()
            );
        }
        throw new ResponseStatusException(HttpStatus.CONFLICT, "Bid could not be accepted, try again");
    }

    /**
     * Idempotent Kafka handler: ignores stale or duplicate events without throwing.
     */
    @Transactional
    public void applyBidPriceUpdate(UUID auctionId, BigDecimal amount, String bidderId) {
        int updated = auctionRepository.updatePriceIfHigher(auctionId, amount, bidderId);
        if (updated > 0) {
            var auction = getRequired(auctionId);
            eventPublisher.publish(auction, AuctionEventType.AUCTION_PRICE_UPDATED);
            return;
        }

        var auction = auctionRepository.findById(auctionId).orElse(null);
        if (auction == null) {
            log.warn("Ignoring bid event for unknown auction {}", auctionId);
            return;
        }
        if (auction.getStatus() != AuctionStatus.LIVE) {
            log.debug("Ignoring bid event for auction {} in status {}", auctionId, auction.getStatus());
            return;
        }
        if (amount.compareTo(auction.getCurrentPrice()) <= 0) {
            log.debug("Ignoring stale bid event for auction {} (amount {} <= {})", auctionId, amount, auction.getCurrentPrice());
        }
    }

    private void resolveWinnerFromBids(Auction auction, String authorizationHeader) {
        if (authorizationHeader == null || authorizationHeader.isBlank()) {
            return;
        }
        bidClient.findLeader(auction.getId(), authorizationHeader).ifPresent(leader -> {
            auction.recordWinningBid(leader.id(), leader.bidderId());
            if (leader.amount().compareTo(auction.getCurrentPrice()) > 0) {
                auction.setCurrentPrice(leader.amount());
            }
        });
    }

    private void assertCanManage(Auction auction, Jwt jwt) {
        if (hasRole(jwt, "ADMIN")) {
            return;
        }
        if (hasRole(jwt, "SELLER") && auction.isOwnedBy(jwt.getSubject())) {
            return;
        }
        throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not allowed to manage this auction");
    }

    private boolean hasRole(Jwt jwt, String role) {
        var realmAccess = jwt.getClaimAsMap("realm_access");
        if (realmAccess == null || !(realmAccess.get("roles") instanceof List<?> roles)) {
            return false;
        }
        return roles.stream().anyMatch(role::equals);
    }
}
