package com.bidflow.bid.web;

import com.bidflow.bid.service.BidService;
import com.bidflow.bid.web.dto.BidResponse;
import com.bidflow.bid.web.dto.BidPageResponse;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/bids/public")
public class PublicBidController {

    private final BidService bidService;

    public PublicBidController(BidService bidService) {
        this.bidService = bidService;
    }

    @GetMapping
    public BidPageResponse listForEndedAuction(
            @RequestParam UUID auctionId,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return BidPageResponse.from(
                bidService.listPublicForEndedAuctionPaged(auctionId, pageable).map(BidResponse::from)
        );
    }
}
