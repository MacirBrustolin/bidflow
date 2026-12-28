package com.bidflow.bid.domain.exception;

/** O lance não cabe na situação atual do leilão. */
public class BidRejectedException extends RuntimeException {

    public BidRejectedException(String message) {
        super(message);
    }
}
