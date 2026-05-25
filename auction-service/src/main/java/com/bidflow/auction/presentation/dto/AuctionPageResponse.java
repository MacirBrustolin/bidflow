package com.bidflow.auction.presentation.dto;

import org.springframework.data.domain.Page;

import java.util.List;

public record AuctionPageResponse(
        List<AuctionResponse> content,
        int page,
        int size,
        long totalElements,
        int totalPages
) {

    public static AuctionPageResponse from(Page<AuctionResponse> page) {
        return new AuctionPageResponse(
                page.getContent(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages()
        );
    }
}
