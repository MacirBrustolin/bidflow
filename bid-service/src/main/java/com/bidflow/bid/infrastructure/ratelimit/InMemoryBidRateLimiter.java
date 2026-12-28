package com.bidflow.bid.infrastructure.ratelimit;

import com.bidflow.bid.application.port.out.BidRateLimitPort;
import com.bidflow.bid.domain.exception.BidRateLimitExceededException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Per-bidder sliding-window rate limit for bid placement.
 */
@Component
public class InMemoryBidRateLimiter implements BidRateLimitPort {

    private final int maxRequests;
    private final Duration window;
    private final Map<String, Deque<Instant>> timestampsByBidder = new ConcurrentHashMap<>();

    public InMemoryBidRateLimiter(
            @Value("${bidflow.bid.rate-limit.max-requests:30}") int maxRequests,
            @Value("${bidflow.bid.rate-limit.window-seconds:60}") int windowSeconds
    ) {
        this.maxRequests = maxRequests;
        this.window = Duration.ofSeconds(windowSeconds);
    }

    @Override
    public void check(String bidderId) {
        var now = Instant.now();
        var windowStart = now.minus(window);
        var timestamps = timestampsByBidder.computeIfAbsent(bidderId, ignored -> new ArrayDeque<>());

        synchronized (timestamps) {
            while (!timestamps.isEmpty() && timestamps.peekFirst().isBefore(windowStart)) {
                timestamps.removeFirst();
            }
            if (timestamps.size() >= maxRequests) {
                throw new BidRateLimitExceededException("Bid rate limit exceeded. Try again in a few seconds.");
            }
            timestamps.addLast(now);
        }
    }
}
