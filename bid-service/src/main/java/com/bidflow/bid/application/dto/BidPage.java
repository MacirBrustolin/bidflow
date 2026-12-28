package com.bidflow.bid.application.dto;

import com.bidflow.bid.domain.model.Bid;

import java.util.List;

public record BidPage(List<Bid> content, int page, int size, long totalElements, int totalPages) {
}
