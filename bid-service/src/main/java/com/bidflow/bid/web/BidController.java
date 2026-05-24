package com.bidflow.bid.web;

import com.bidflow.bid.service.BidService;
import com.bidflow.bid.web.dto.BidResponse;
import com.bidflow.bid.web.dto.PlaceBidRequest;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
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
    public List<BidResponse> list(@RequestParam UUID auctionId) {
        return bidService.listByAuction(auctionId).stream()
                .map(BidResponse::from)
                .toList();
    }

    @GetMapping("/{id}")
    public BidResponse get(@PathVariable UUID id) {
        return BidResponse.from(bidService.getRequired(id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('BIDDER', 'ADMIN')")
    public BidResponse place(
            @Valid @RequestBody PlaceBidRequest request,
            @AuthenticationPrincipal Jwt jwt,
            HttpServletRequest httpRequest
    ) {
        var authorization = httpRequest.getHeader("Authorization");
        return BidResponse.from(bidService.place(request, jwt, authorization));
    }
}
