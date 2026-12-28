package com.bidflow.bid.infrastructure.web;

import com.bidflow.bid.application.dto.PlaceBidCommand;
import com.bidflow.bid.application.dto.PlaceBidResult;
import com.bidflow.bid.application.port.in.PlaceBidUseCase;
import com.bidflow.bid.application.port.in.QueryBidsUseCase;
import com.bidflow.bid.domain.model.BidStatus;
import com.bidflow.bid.infrastructure.web.dto.BidPageResponse;
import com.bidflow.bid.infrastructure.web.dto.BidResponse;
import com.bidflow.bid.infrastructure.web.dto.PlaceBidRequest;
import com.bidflow.bid.infrastructure.web.dto.ProxyBidResponse;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/bids")
public class BidController {

    private final PlaceBidUseCase placeBid;
    private final QueryBidsUseCase queryBids;

    public BidController(PlaceBidUseCase placeBid, QueryBidsUseCase queryBids) {
        this.placeBid = placeBid;
        this.queryBids = queryBids;
    }

    @GetMapping
    public BidPageResponse list(
            @RequestParam UUID auctionId,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return BidPageResponse.from(
                queryBids.listByAuction(auctionId, pageable.getPageNumber(), pageable.getPageSize()));
    }

    @GetMapping("/leader")
    public BidResponse leader(@RequestParam UUID auctionId) {
        return BidResponse.from(queryBids.getLeader(auctionId));
    }

    @GetMapping("/proxy")
    public ProxyBidResponse proxyBid(
            @RequestParam UUID auctionId,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return queryBids.findProxyBid(auctionId, jwt.getSubject())
                .map(proxy -> new ProxyBidResponse(proxy.maxAmount()))
                .orElse(new ProxyBidResponse(null));
    }

    @GetMapping("/{id}")
    public BidResponse get(@PathVariable UUID id) {
        return BidResponse.from(queryBids.getById(id));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('BIDDER', 'ADMIN')")
    public ResponseEntity<BidResponse> place(
            @Valid @RequestBody PlaceBidRequest request,
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey
    ) {
        var result = placeBid.place(new PlaceBidCommand(
                request.auctionId(),
                jwt.getSubject(),
                jwt.getClaimAsString("preferred_username"),
                request.amount(),
                request.maxAmount(),
                idempotencyKey
        ));
        return ResponseEntity.status(statusOf(result)).body(BidResponse.from(result.bid()));
    }

    /** 202 diz "recebi, mas ainda não terminei". O cliente acompanha em GET /bids/{id}. */
    private static HttpStatus statusOf(PlaceBidResult result) {
        if (result.bid().status() == BidStatus.PENDING) {
            return HttpStatus.ACCEPTED;
        }
        return result.replayed() ? HttpStatus.OK : HttpStatus.CREATED;
    }
}
