package com.bidflow.bid.infrastructure.web.dto;

import com.bidflow.bid.application.dto.BidPage;

import java.util.List;

public record BidPageResponse(
        List<BidResponse> content,
        int page,
        int size,
        long totalElements,
        int totalPages
) {

    public static BidPageResponse from(BidPage page) {
        return new BidPageResponse(
                page.content().stream().map(BidResponse::from).toList(),
                page.page(),
                page.size(),
                page.totalElements(),
                page.totalPages()
        );
    }
}
