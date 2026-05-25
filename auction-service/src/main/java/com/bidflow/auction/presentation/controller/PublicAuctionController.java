package com.bidflow.auction.presentation.controller;

import com.bidflow.auction.service.AuctionService;
import com.bidflow.auction.presentation.dto.AuctionPageResponse;
import com.bidflow.auction.presentation.dto.AuctionResponse;
import com.bidflow.auction.presentation.dto.AuctionSort;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/auctions/public")
public class PublicAuctionController {

    private final AuctionService auctionService;

    public PublicAuctionController(AuctionService auctionService) {
        this.auctionService = auctionService;
    }

    @GetMapping
    public AuctionPageResponse listEnded(
            @RequestParam(required = false) String q,
            @RequestParam(required = false, defaultValue = "NEWEST") AuctionSort sort,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        var page = auctionService.listPublicEnded(q, sort, pageable);
        return AuctionPageResponse.from(page.map(auction -> AuctionResponse.from(auction, false, false)));
    }

    @GetMapping("/{id}")
    public AuctionResponse getEnded(@PathVariable UUID id) {
        return AuctionResponse.from(auctionService.getPublicEnded(id), false, false);
    }
}
