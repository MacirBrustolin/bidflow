package com.bidflow.bid.ratelimit;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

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
public class BidRateLimiter {

    private final int maxRequests;
    private final Duration window;
    private final Map<String, Deque<Instant>> timestampsByBidder = new ConcurrentHashMap<>();

    public BidRateLimiter(
            @Value("${bidflow.bid.rate-limit.max-requests:30}") int maxRequests,
            @Value("${bidflow.bid.rate-limit.window-seconds:60}") int windowSeconds
    ) {
        this.maxRequests = maxRequests;
        this.window = Duration.ofSeconds(windowSeconds);
    }

    public void check(String bidderId) {
        var now = Instant.now();
        var windowStart = now.minus(window);
        var timestamps = timestampsByBidder.computeIfAbsent(bidderId, ignored -> new ArrayDeque<>());

        synchronized (timestamps) {
            while (!timestamps.isEmpty() && timestamps.peekFirst().isBefore(windowStart)) {
                timestamps.removeFirst();
            }
            if (timestamps.size() >= maxRequests) {
                throw new ResponseStatusException(
                        HttpStatus.TOO_MANY_REQUESTS,
                        "Bid rate limit exceeded. Try again in a few seconds."
                );
            }
            timestamps.addLast(now);
        }
    }
}
