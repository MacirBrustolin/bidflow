package com.bidflow.auction.presentation.controller;

import com.bidflow.auction.domain.entity.Auction;
import com.bidflow.auction.domain.enums.AuctionStatus;
import com.bidflow.auction.service.AuctionService;
import com.bidflow.auction.presentation.dto.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/auctions")
public class AuctionController {

    private final AuctionService auctionService;

    public AuctionController(AuctionService auctionService) {
        this.auctionService = auctionService;
    }

    private static String username(Jwt jwt) {
        var value = jwt.getClaim("preferred_username");
        return value != null ? value.toString() : jwt.getSubject();
    }

    @GetMapping
    public AuctionPageResponse list(
            @RequestParam(required = false) AuctionStatus status,
            @RequestParam(required = false) String sellerId,
            @RequestParam(required = false) String q,
            @RequestParam(required = false, defaultValue = "false") boolean watched,
            @RequestParam(required = false, defaultValue = "NEWEST") AuctionSort sort,
            @PageableDefault(size = 50) Pageable pageable,
            @AuthenticationPrincipal Jwt jwt
    ) {
        var watcherId = watched && jwt != null ? jwt.getSubject() : null;
        var page = auctionService.listPaged(status, sellerId, q, watched, watcherId, sort, pageable);
        return toPageResponse(page, jwt);
    }

    @GetMapping("/{id}")
    public AuctionResponse get(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        var auction = auctionService.getRequired(id);
        return toResponse(auction, jwt);
    }

    @GetMapping("/{id}/snapshot-system")
    public AuctionResponse getSnapshotSystem(
            @PathVariable UUID id,
            @RequestHeader(value = "X-Bidflow-Internal-Service", required = false) String internalService
    ) {
        if (!"bid-service".equals(internalService)) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.FORBIDDEN,
                    "Internal snapshot only"
            );
        }
        return AuctionResponse.from(auctionService.getRequired(id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('SELLER', 'ADMIN')")
    public AuctionResponse create(
            @Valid @RequestBody CreateAuctionRequest request,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return toResponse(auctionService.create(request, jwt.getSubject(), username(jwt)), jwt);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('SELLER', 'ADMIN')")
    public AuctionResponse update(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateAuctionRequest request,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return toResponse(auctionService.update(id, request, jwt), jwt);
    }

    @PostMapping("/{id}/start")
    @PreAuthorize("hasAnyRole('SELLER', 'ADMIN')")
    public AuctionResponse start(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        return toResponse(auctionService.start(id, jwt), jwt);
    }

    @PostMapping("/{id}/end")
    @PreAuthorize("hasAnyRole('SELLER', 'ADMIN')")
    public AuctionResponse end(
            @PathVariable UUID id,
            @AuthenticationPrincipal Jwt jwt,
            HttpServletRequest httpRequest
    ) {
        return toResponse(
                auctionService.end(id, jwt, httpRequest.getHeader("Authorization")),
                jwt
        );
    }

    @PostMapping("/{id}/accept-bid-system")
    public AuctionResponse acceptBidSystem(
            @PathVariable UUID id,
            @Valid @RequestBody SystemAcceptBidRequest request,
            @RequestHeader(value = "X-Bidflow-Internal-Service", required = false) String internalService
    ) {
        if (!"bid-service".equals(internalService)) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.FORBIDDEN,
                    "Internal bid acceptance only"
            );
        }
        return AuctionResponse.from(auctionService.acceptBid(id, request.amount(), request.bidderId()));
    }

    @PostMapping("/{id}/accept-bid")
    @PreAuthorize("hasAnyRole('BIDDER', 'ADMIN')")
    public AuctionResponse acceptBid(
            @PathVariable UUID id,
            @Valid @RequestBody AcceptBidRequest request,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return toResponse(auctionService.acceptBid(id, request.amount(), jwt.getSubject()), jwt);
    }

    private AuctionPageResponse toPageResponse(org.springframework.data.domain.Page<Auction> page, Jwt jwt) {
        var watchedIds = auctionService.watchedAuctionIds(jwt != null ? jwt.getSubject() : null, page.getContent());
        return AuctionPageResponse.from(page.map(auction -> toResponse(auction, jwt, watchedIds)));
    }

    private AuctionResponse toResponse(Auction auction, Jwt jwt) {
        var watchedIds = auctionService.watchedAuctionIds(
                jwt != null ? jwt.getSubject() : null,
                java.util.List.of(auction)
        );
        return toResponse(auction, jwt, watchedIds);
    }

    private AuctionResponse toResponse(Auction auction, Jwt jwt, java.util.Set<UUID> watchedIds) {
        var watched = jwt != null && watchedIds.contains(auction.getId());
        var showReserve = auctionService.canViewReserveAmount(auction, jwt);
        return AuctionResponse.from(auction, watched, showReserve);
    }
}
