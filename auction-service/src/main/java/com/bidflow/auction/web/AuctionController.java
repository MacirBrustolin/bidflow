package com.bidflow.auction.web;

import com.bidflow.auction.domain.AuctionStatus;
import com.bidflow.auction.service.AuctionService;
import com.bidflow.auction.web.dto.AcceptBidRequest;
import com.bidflow.auction.web.dto.AuctionResponse;
import com.bidflow.auction.web.dto.CreateAuctionRequest;
import com.bidflow.auction.web.dto.UpdateAuctionRequest;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/auctions")
public class AuctionController {

    private final AuctionService auctionService;

    public AuctionController(AuctionService auctionService) {
        this.auctionService = auctionService;
    }

    @GetMapping
    public List<AuctionResponse> list(
            @RequestParam(required = false) AuctionStatus status,
            @RequestParam(required = false) String sellerId
    ) {
        return auctionService.list(status, sellerId).stream()
                .map(AuctionResponse::from)
                .toList();
    }

    @GetMapping("/{id}")
    public AuctionResponse get(@PathVariable UUID id) {
        return AuctionResponse.from(auctionService.getRequired(id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('SELLER', 'ADMIN')")
    public AuctionResponse create(
            @Valid @RequestBody CreateAuctionRequest request,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return AuctionResponse.from(auctionService.create(request, jwt.getSubject()));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('SELLER', 'ADMIN')")
    public AuctionResponse update(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateAuctionRequest request,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return AuctionResponse.from(auctionService.update(id, request, jwt));
    }

    @PostMapping("/{id}/start")
    @PreAuthorize("hasAnyRole('SELLER', 'ADMIN')")
    public AuctionResponse start(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        return AuctionResponse.from(auctionService.start(id, jwt));
    }

    @PostMapping("/{id}/end")
    @PreAuthorize("hasAnyRole('SELLER', 'ADMIN')")
    public AuctionResponse end(
            @PathVariable UUID id,
            @AuthenticationPrincipal Jwt jwt,
            HttpServletRequest httpRequest
    ) {
        return AuctionResponse.from(auctionService.end(id, jwt, httpRequest.getHeader("Authorization")));
    }

    @PostMapping("/{id}/accept-bid")
    @PreAuthorize("hasAnyRole('BIDDER', 'ADMIN')")
    public AuctionResponse acceptBid(
            @PathVariable UUID id,
            @Valid @RequestBody AcceptBidRequest request,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return AuctionResponse.from(auctionService.acceptBid(id, request.amount(), jwt.getSubject()));
    }
}
