package com.bidflow.bid.ratelimit;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BidRateLimiterTest {

    @Test
    void check_allowsRequestsWithinWindow() {
        var limiter = new BidRateLimiter(3, 60);

        assertThatCode(() -> {
            limiter.check("bidder-1");
            limiter.check("bidder-1");
            limiter.check("bidder-1");
        }).doesNotThrowAnyException();
    }

    @Test
    void check_rejectsWhenLimitExceeded() {
        var limiter = new BidRateLimiter(2, 60);

        limiter.check("bidder-1");
        limiter.check("bidder-1");

        assertThatThrownBy(() -> limiter.check("bidder-1"))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("rate limit");
    }

    @Test
    void check_isolatedPerBidder() {
        var limiter = new BidRateLimiter(1, 60);

        limiter.check("bidder-a");

        assertThatCode(() -> limiter.check("bidder-b")).doesNotThrowAnyException();
    }
}
