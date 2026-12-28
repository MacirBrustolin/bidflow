package com.bidflow.auction.service;

import com.bidflow.auction.client.BidClient;
import com.bidflow.auction.domain.dto.LeaderBid;
import com.bidflow.auction.domain.entity.AcceptedBid;
import com.bidflow.auction.domain.entity.Auction;
import com.bidflow.auction.domain.enums.AuctionEventType;
import com.bidflow.auction.domain.enums.AuctionStatus;
import com.bidflow.auction.messaging.AuctionEventPublisher;
import com.bidflow.auction.repository.AcceptedBidRepository;
import com.bidflow.auction.repository.AuctionRepository;
import com.bidflow.auction.repository.specifications.AuctionSpecifications;
import com.bidflow.auction.presentation.dto.AcceptedBidResponse;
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
    private final AcceptedBidRepository acceptedBidRepository;
    private final AuctionEventPublisher eventPublisher;
    private final BidClient bidClient;
    private final WatchlistService watchlistService;
    private final OrderService orderService;
    private final Duration antiSnipeWindow;
    private final Duration antiSnipeExtension;

    public AuctionService(
            AuctionRepository auctionRepository,
            AcceptedBidRepository acceptedBidRepository,
            AuctionEventPublisher eventPublisher,
            BidClient bidClient,
            WatchlistService watchlistService,
            OrderService orderService,
            @Value("${bidflow.auction.anti-snipe.window-seconds:30}") int antiSnipeWindowSeconds,
            @Value("${bidflow.auction.anti-snipe.extend-seconds:30}") int antiSnipeExtendSeconds
    ) {
        this.auctionRepository = auctionRepository;
        this.acceptedBidRepository = acceptedBidRepository;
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

    /**
     * Para quem vai alterar o leilão: ninguém mais o altera até o fim desta transação.
     */
    private Auction getRequiredForUpdate(UUID id) {
        return auctionRepository.findByIdForUpdate(id)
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
        var auction = getRequiredForUpdate(id);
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
        var auction = getRequiredForUpdate(id);
        assertCanManage(auction, jwt);
        auction.markLive();
        auction = auctionRepository.save(auction);
        eventPublisher.publish(auction, AuctionEventType.AUCTION_STARTED);
        return auction;
    }

    @Transactional
    public Auction end(UUID id, Jwt jwt, String authorizationHeader) {
        // A chamada ao outro serviço vem antes da trava. Com a linha trancada, todos os lances esperariam a resposta.
        var highestBid = bidClient.findLeader(id, authorizationHeader).orElse(null);
        var auction = getRequiredForUpdate(id);
        assertCanManage(auction, jwt);
        return finishEnding(auction, highestBid);
    }

    @Transactional(readOnly = true)
    public List<UUID> expiredAuctionIds() {
        return auctionRepository.findIdsByStatusAndEndsAtBefore(AuctionStatus.LIVE, Instant.now());
    }

    /**
     * @return false se, entre a busca e a trava, o leilão já foi encerrado ou ganhou mais tempo com um lance
     */
    @Transactional
    public boolean endExpired(UUID id) {
        var auction = getRequiredForUpdate(id);
        if (auction.getStatus() != AuctionStatus.LIVE || !auction.isPastDeadline(Instant.now())) {
            return false;
        }
        finishEnding(auction, null);
        log.info("Auto-ended auction {} at scheduled endsAt {}", id, auction.getEndsAt());
        return true;
    }

    /**
     * O vencedor e o preço são os do leilão. O lance que veio do bid-service só completa com o id e o nome, e só se for
     * mesmo o vencedor: um lance maior pode ter sido aceito depois da consulta.
     */
    private Auction finishEnding(Auction auction, LeaderBid highestBid) {
        auction.markEnded();
        String winnerUsername = null;
        if (highestBid != null && auction.isWonBy(highestBid.bidderId(), highestBid.amount())) {
            auction.setWinningBidId(highestBid.id());
            winnerUsername = highestBid.bidderUsername();
        }
        auction.applyReserveOutcome();
        var saved = auctionRepository.save(auction);
        eventPublisher.publish(saved, AuctionEventType.AUCTION_ENDED, winnerUsername, null);
        orderService.createFromEndedAuction(saved, winnerUsername);
        return saved;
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
    public AcceptedBidResponse acceptBid(UUID auctionId, UUID bidId, BigDecimal amount, String bidderId) {
        var auction = getRequiredForUpdate(auctionId);
        // Vem antes das regras: um lance já aceito continua aceito, mesmo que o leilão tenha seguido ou encerrado
        var repeated = acceptedBidRepository.findById(bidId);
        if (repeated.isPresent()) {
            return new AcceptedBidResponse(bidId, auction.getTitle(), repeated.get().getPreviousLeaderId());
        }
        if (auction.isOwnedBy(bidderId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Seller cannot bid on own auction");
        }
        if (auction.getStatus() == AuctionStatus.ENDED || auction.isPastDeadline(Instant.now())) {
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

        var previousLeaderId = auction.getLeadingBidderId();
        auction.acceptBid(amount, bidderId);
        acceptedBidRepository.save(new AcceptedBid(bidId, auctionId, bidderId, amount, previousLeaderId));
        finalizeAcceptedBid(auction);
        return new AcceptedBidResponse(bidId, auction.getTitle(), previousLeaderId);
    }

    @Transactional
    public void applyBidPriceUpdate(UUID auctionId, BigDecimal amount, String bidderId) {
        int updated = auctionRepository.updatePriceIfHigher(auctionId, amount, bidderId, AuctionStatus.LIVE);
        if (updated > 0) {
            finalizeAcceptedBid(getRequired(auctionId));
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

    private void finalizeAcceptedBid(Auction auction) {
        var extended = maybeExtendEndsAt(auction);
        eventPublisher.publish(auction, AuctionEventType.AUCTION_PRICE_UPDATED);
        if (extended) {
            eventPublisher.publish(auction, AuctionEventType.AUCTION_EXTENDED);
        }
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

    @Transactional(readOnly = true)
    public List<UUID> endingSoonAuctionIds() {
        var now = Instant.now();
        return auctionRepository.findIdsToNotifyEndingSoon(AuctionStatus.LIVE, now, now.plus(Duration.ofMinutes(15)));
    }

    @Transactional
    public boolean notifyEndingSoon(UUID id) {
        var auction = getRequiredForUpdate(id);
        if (auction.getStatus() != AuctionStatus.LIVE || auction.isEndingSoonNotified()) {
            return false;
        }
        auction.setEndingSoonNotified(true);
        auctionRepository.save(auction);
        eventPublisher.publish(auction, AuctionEventType.AUCTION_ENDING_SOON);
        return true;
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
