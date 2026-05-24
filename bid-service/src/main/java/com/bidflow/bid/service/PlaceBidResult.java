package com.bidflow.bid.service;

import com.bidflow.bid.domain.Bid;

public record PlaceBidResult(Bid bid, boolean replayed) {
}
