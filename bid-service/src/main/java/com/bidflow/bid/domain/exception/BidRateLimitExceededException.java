package com.bidflow.bid.domain.exception;

public class BidRateLimitExceededException extends RuntimeException {

    public BidRateLimitExceededException(String message) {
        super(message);
    }
}
