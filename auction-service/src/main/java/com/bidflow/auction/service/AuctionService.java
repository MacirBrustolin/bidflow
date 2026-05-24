package com.bidflow.auction.service;

import com.bidflow.auction.domain.Auction;
import com.bidflow.auction.domain.AuctionStatus;
import com.bidflow.auction.messaging.AuctionEventPublisher;
import com.bidflow.auction.messaging.AuctionEventType;
import com.bidflow.auction.repository.AuctionRepository;
import com.bidflow.auction.web.dto.CreateAuctionRequest;
import com.bidflow.auction.web.dto.UpdateAuctionRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

@Service
public class AuctionService {

    private final AuctionRepository auctionRepository;
    private final AuctionEventPublisher eventPublisher;

    public AuctionService(AuctionRepository auctionRepository, AuctionEventPublisher eventPublisher) {
        this.auctionRepository = auctionRepository;
        this.eventPublisher = eventPublisher;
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
    public Auction end(UUID id, Jwt jwt) {
        var auction = getRequired(id);
        assertCanManage(auction, jwt);
        auction.markEnded();
        auction = auctionRepository.save(auction);
        eventPublisher.publish(auction, AuctionEventType.AUCTION_ENDED);
        return auction;
    }

    @Transactional
    public void updateCurrentPrice(UUID auctionId, java.math.BigDecimal newPrice) {
        var auction = getRequired(auctionId);
        if (auction.getStatus() != AuctionStatus.LIVE) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Auction is not live");
        }
        auction.setCurrentPrice(newPrice);
        auction = auctionRepository.save(auction);
        eventPublisher.publish(auction, AuctionEventType.AUCTION_PRICE_UPDATED);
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
