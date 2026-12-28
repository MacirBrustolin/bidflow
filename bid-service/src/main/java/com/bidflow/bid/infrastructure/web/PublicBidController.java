package com.bidflow.bid.infrastructure.web;

import com.bidflow.bid.application.port.in.QueryBidsUseCase;
import com.bidflow.bid.infrastructure.web.dto.BidPageResponse;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/bids/public")
public class PublicBidController {

    private final QueryBidsUseCase queryBids;

    public PublicBidController(QueryBidsUseCase queryBids) {
        this.queryBids = queryBids;
    }

    @GetMapping
    public BidPageResponse listForEndedAuction(
            @RequestParam UUID auctionId,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return BidPageResponse.from(
                queryBids.listByEndedAuction(auctionId, pageable.getPageNumber(), pageable.getPageSize()));
    }
}
