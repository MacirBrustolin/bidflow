package com.bidflow.bid.application.port.out;

public interface BidRateLimitPort {

    /** Conta mais um lance desta pessoa e lança uma exceção se ela passou do limite. */
    void check(String bidderId);
}
