package com.bidflow.bid.web;

import com.bidflow.bid.service.BidService;
import com.bidflow.bid.web.dto.BidResponse;
import com.bidflow.bid.web.dto.PlaceBidRequest;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import com.bidflow.bid.web.dto.BidPageResponse;
import com.bidflow.bid.web.dto.ProxyBidResponse;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/bids")
public class BidController {

    private final BidService bidService;

    public BidController(BidService bidService) {
        this.bidService = bidService;
    }

    @GetMapping
    public BidPageResponse list(
            @RequestParam UUID auctionId,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return BidPageResponse.from(
                bidService.listByAuctionPaged(auctionId, pageable).map(BidResponse::from)
        );
    }

    @GetMapping("/leader")
    public BidResponse leader(@RequestParam UUID auctionId) {
        return BidResponse.from(bidService.findLeader(auctionId));
    }

    @GetMapping("/proxy")
    public ProxyBidResponse proxyBid(
            @RequestParam UUID auctionId,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return bidService.findProxyBid(auctionId, jwt.getSubject())
                .map(p -> new ProxyBidResponse(p.getMaxAmount()))
                .orElse(new ProxyBidResponse(null));
    }

    @GetMapping("/{id}")
    public BidResponse get(@PathVariable UUID id) {
        return BidResponse.from(bidService.getRequired(id));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('BIDDER', 'ADMIN')")
    public ResponseEntity<BidResponse> place(
            @Valid @RequestBody PlaceBidRequest request,
            @AuthenticationPrincipal Jwt jwt,
            HttpServletRequest httpRequest,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey
    ) {
        var authorization = httpRequest.getHeader("Authorization");
        var result = bidService.place(request, jwt, authorization, idempotencyKey);
        var status = result.replayed() ? HttpStatus.OK : HttpStatus.CREATED;
        return ResponseEntity.status(status).body(BidResponse.from(result.bid()));
    }
}
