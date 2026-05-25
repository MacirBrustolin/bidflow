package com.bidflow.auction.service;

import com.bidflow.auction.client.BidClient;
import com.bidflow.auction.domain.dto.LeaderBid;
import com.bidflow.auction.domain.entity.Auction;
import com.bidflow.auction.domain.enums.AuctionEventType;
import com.bidflow.auction.domain.enums.AuctionStatus;
import com.bidflow.auction.messaging.AuctionEventPublisher;
import com.bidflow.auction.repository.AuctionRepository;
import com.bidflow.auction.repository.specifications.AuctionSpecifications;
import com.bidflow.auction.presentation.dto.AuctionSort;
import com.bidflow.auction.presentation.dto.CreateAuctionRequest;
import com.bidflow.auction.presentation.dto.UpdateAuctionRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class AuctionService {

    private static final Logger log = LoggerFactory.getLogger(AuctionService.class);

    private final AuctionRepository auctionRepository;
    private final AuctionEventPublisher eventPublisher;
    private final BidClient bidClient;
    private final WatchlistService watchlistService;
    private final OrderService orderService;
    private final Duration antiSnipeWindow;
    private final Duration antiSnipeExtension;

    public AuctionService(
            AuctionRepository auctionRepository,
            AuctionEventPublisher eventPublisher,
            BidClient bidClient,
            WatchlistService watchlistService,
            OrderService orderService,
            @Value("${bidflow.auction.anti-snipe.window-seconds:30}") int antiSnipeWindowSeconds,
            @Value("${bidflow.auction.anti-snipe.extend-seconds:30}") int antiSnipeExtendSeconds
    ) {
        this.auctionRepository = auctionRepository;
        this.eventPublisher = eventPublisher;
        this.bidClient = bidClient;
        this.watchlistService = watchlistService;
        this.orderService = orderService;
        this.antiSnipeWindow = Duration.ofSeconds(antiSnipeWindowSeconds);
        this.antiSnipeExtension = Duration.ofSeconds(antiSnipeExtendSeconds);
    }

    @Transactional(readOnly = true)
    public List<Auction> list(AuctionStatus status, String sellerId) {
        return listPaged(status, sellerId, null, false, null, null, Pageable.unpaged()).getContent();
    }

    @Transactional(readOnly = true)
    public Page<Auction> listPaged(
            AuctionStatus status,
            String sellerId,
            String search,
            boolean watchedOnly,
            String watcherUserId,
            AuctionSort sort,
            Pageable pageable
    ) {
        var spec = AuctionSpecifications.filtered(status, sellerId, search, watchedOnly, watcherUserId);
        return auctionRepository.findAll(spec, withSort(pageable, sort));
    }

    @Transactional(readOnly = true)
    public Page<Auction> listPublicEnded(String search, AuctionSort sort, Pageable pageable) {
        return listPaged(AuctionStatus.ENDED, null, search, false, null, sort, pageable);
    }

    @Transactional(readOnly = true)
    public Set<UUID> watchedAuctionIds(String userId, List<Auction> auctions) {
        if (userId == null || auctions.isEmpty()) {
            return Collections.emptySet();
        }
        var ids = auctions.stream().map(Auction::getId).collect(Collectors.toSet());
        return watchlistService.watchedAmong(userId, ids);
    }

    public boolean canViewReserveAmount(Auction auction, Jwt jwt) {
        if (jwt == null) {
            return false;
        }
        return hasRole(jwt, "ADMIN") || auction.isOwnedBy(jwt.getSubject());
    }

    @Transactional(readOnly = true)
    public Auction getPublicEnded(UUID id) {
        var auction = getRequired(id);
        if (auction.getStatus() != AuctionStatus.ENDED) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Auction is not public until it has ended");
        }
        return auction;
    }

    @Transactional(readOnly = true)
    public Auction getRequired(UUID id) {
        return auctionRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Auction not found"));
    }

    @Transactional
    public Auction create(CreateAuctionRequest request, String sellerId, String sellerUsername) {
        var minIncrement = request.minBidIncrement() != null
                ? request.minBidIncrement()
                : new BigDecimal("1.00");
        var auction = new Auction(
                request.title(),
                request.description(),
                sellerId,
                request.startingPrice(),
                minIncrement,
                request.endsAt()
        );
        if (request.reservePrice() != null) {
            if (request.reservePrice().compareTo(request.startingPrice()) < 0) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Reserve price must be at least the starting price"
                );
            }
            auction.setReservePrice(request.reservePrice());
        }
        auction.setSellerUsername(sellerUsername);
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
        if (request.minBidIncrement() != null) {
            auction.setMinBidIncrement(request.minBidIncrement());
        }
        if (request.endsAt() != null) {
            auction.setEndsAt(request.endsAt());
        }
        if (request.reservePrice() != null) {
            if (request.reservePrice().compareTo(auction.getStartingPrice()) < 0) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Reserve price must be at least the starting price"
                );
            }
            auction.setReservePrice(request.reservePrice());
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
        return finishEnding(auction, authorizationHeader);
    }

    @Transactional
    public int endExpiredAuctions() {
        var expired = auctionRepository.findByStatusAndEndsAtBefore(AuctionStatus.LIVE, Instant.now());
        for (var auction : expired) {
            endExpired(auction.getId());
        }
        return expired.size();
    }

    @Transactional
    public Auction endExpired(UUID id) {
        var auction = getRequired(id);
        if (auction.getStatus() != AuctionStatus.LIVE) {
            return auction;
        }
        if (auction.getEndsAt() == null || !auction.getEndsAt().isBefore(Instant.now())) {
            return auction;
        }
        resolveWinnerFromBids(auction, null);
        var ended = finishEnding(auction, null);
        log.info("Auto-ended auction {} at scheduled endsAt {}", id, ended.getEndsAt());
        return ended;
    }

    private Auction finishEnding(Auction auction, String authorizationHeader) {
        auction.markEnded();
        auction.applyReserveOutcome();
        var saved = auctionRepository.save(auction);
        var winnerUsername = resolveWinnerUsername(saved, authorizationHeader);
        eventPublisher.publish(saved, AuctionEventType.AUCTION_ENDED, winnerUsername, null);
        orderService.createFromEndedAuction(saved, winnerUsername);
        return saved;
    }

    private String resolveWinnerUsername(Auction auction, String authorizationHeader) {
        if (authorizationHeader == null || authorizationHeader.isBlank()) {
            return null;
        }
        return bidClient.findLeader(auction.getId(), authorizationHeader)
                .map(LeaderBid::bidderUsername)
                .orElse(null);
    }

    private Pageable withSort(Pageable pageable, AuctionSort sort) {
        Sort order = switch (sort != null ? sort : AuctionSort.NEWEST) {
            case ENDING_SOON -> Sort.by(
                    Sort.Order.asc("endsAt").nullsLast(),
                    Sort.Order.desc("createdAt")
            );
            case PRICE_HIGH -> Sort.by(Sort.Order.desc("currentPrice"));
            case PRICE_LOW -> Sort.by(Sort.Order.asc("currentPrice"));
            case NEWEST -> Sort.by(Sort.Order.desc("createdAt"));
        };
        return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), order);
    }


    @Transactional
    public Auction acceptBid(UUID auctionId, BigDecimal amount, String bidderId) {
        var auction = getRequired(auctionId);
        if (auction.isOwnedBy(bidderId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Seller cannot bid on own auction");
        }
        if (auction.getStatus() == AuctionStatus.ENDED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Auction has ended");
        }
        if (auction.getStatus() != AuctionStatus.LIVE) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Auction is not live");
        }
        if (amount.compareTo(auction.minimumNextBid()) < 0) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Bid must be at least " + auction.minimumNextBid()
                            + " (current " + auction.getCurrentPrice()
                            + " + increment " + auction.getMinBidIncrement() + ")"
            );
        }

        int updated = auctionRepository.updatePriceIfHigher(auctionId, amount, bidderId, AuctionStatus.LIVE);
        if (updated > 0) {
            return finalizeAcceptedBid(auctionId);
        }

        throw new ResponseStatusException(HttpStatus.CONFLICT, "Bid could not be accepted, try again");
    }

    @Transactional
    public void applyBidPriceUpdate(UUID auctionId, BigDecimal amount, String bidderId) {
        int updated = auctionRepository.updatePriceIfHigher(auctionId, amount, bidderId, AuctionStatus.LIVE);
        if (updated > 0) {
            finalizeAcceptedBid(auctionId);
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

    private Auction finalizeAcceptedBid(UUID auctionId) {
        var auction = getRequired(auctionId);
        var extended = maybeExtendEndsAt(auction);
        eventPublisher.publish(auction, AuctionEventType.AUCTION_PRICE_UPDATED);
        if (extended) {
            eventPublisher.publish(auction, AuctionEventType.AUCTION_EXTENDED);
        }
        return auction;
    }

    private boolean maybeExtendEndsAt(Auction auction) {
        var endsAt = auction.getEndsAt();
        if (endsAt == null || auction.getStatus() != AuctionStatus.LIVE) {
            return false;
        }
        var now = Instant.now();
        if (!endsAt.isAfter(now)) {
            return false;
        }
        var timeUntilEnd = Duration.between(now, endsAt);
        if (timeUntilEnd.compareTo(antiSnipeWindow) > 0) {
            return false;
        }
        var newEndsAt = now.plus(antiSnipeExtension);
        if (!newEndsAt.isAfter(endsAt)) {
            return false;
        }
        auction.setEndsAt(newEndsAt);
        auctionRepository.save(auction);
        log.info("Anti-sniping extended auction {} until {}", auction.getId(), newEndsAt);
        return true;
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

    @Transactional
    public int notifyEndingSoon() {
        var threshold = Instant.now().plus(java.time.Duration.ofMinutes(15));
        var now = Instant.now();
        var candidates = auctionRepository.findByStatusAndEndsAtBefore(AuctionStatus.LIVE, threshold).stream()
                .filter(a -> a.getEndsAt() != null && a.getEndsAt().isAfter(now))
                .filter(a -> !a.isEndingSoonNotified())
                .toList();
        for (var auction : candidates) {
            auction.setEndingSoonNotified(true);
            auctionRepository.save(auction);
            eventPublisher.publish(auction, AuctionEventType.AUCTION_ENDING_SOON);
        }
        return candidates.size();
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
