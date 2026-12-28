package com.bidflow.bid.infrastructure.ratelimit;

import com.bidflow.bid.domain.exception.BidRateLimitExceededException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InMemoryBidRateLimiterTest {

    @Test
    void check_allowsRequestsWithinWindow() {
        var limiter = new InMemoryBidRateLimiter(3, 60);

        assertThatCode(() -> {
            limiter.check("bidder-1");
            limiter.check("bidder-1");
            limiter.check("bidder-1");
        }).doesNotThrowAnyException();
    }

    @Test
    void check_rejectsWhenLimitExceeded() {
        var limiter = new InMemoryBidRateLimiter(2, 60);

        limiter.check("bidder-1");
        limiter.check("bidder-1");

        assertThatThrownBy(() -> limiter.check("bidder-1"))
                .isInstanceOf(BidRateLimitExceededException.class)
                .hasMessageContaining("rate limit");
    }

    @Test
    void check_isolatedPerBidder() {
        var limiter = new InMemoryBidRateLimiter(1, 60);

        limiter.check("bidder-a");

        assertThatCode(() -> limiter.check("bidder-b")).doesNotThrowAnyException();
    }
}
