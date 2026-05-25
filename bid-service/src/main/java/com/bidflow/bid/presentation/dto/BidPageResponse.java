package com.bidflow.bid.web.dto;

import org.springframework.data.domain.Page;

import java.util.List;

public record BidPageResponse(
        List<BidResponse> content,
        int page,
        int size,
        long totalElements,
        int totalPages
) {

    public static BidPageResponse from(Page<BidResponse> page) {
        return new BidPageResponse(
                page.getContent(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages()
        );
    }
}
