package com.bidflow.bid.infrastructure.ratelimit;

import com.bidflow.bid.application.port.out.BidRateLimitPort;
import com.bidflow.bid.domain.exception.BidRateLimitExceededException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

/** Limite de lances por pessoa, contado no Redis para valer em todas as réplicas juntas. */
@Component
public class RedisBidRateLimiter implements BidRateLimitPort {

    private static final Logger log = LoggerFactory.getLogger(RedisBidRateLimiter.class);
    private static final String KEY_PREFIX = "bid-service:rate-limit:";
    private static final RedisScript<Long> SLIDING_WINDOW =
            RedisScript.of(new ClassPathResource("redis/sliding-window.lua"), Long.class);

    private final StringRedisTemplate redis;
    private final int maxRequests;
    private final Duration window;

    public RedisBidRateLimiter(
            StringRedisTemplate redis,
            @Value("${bidflow.bid.rate-limit.max-requests:30}") int maxRequests,
            @Value("${bidflow.bid.rate-limit.window-seconds:60}") int windowSeconds
    ) {
        this.redis = redis;
        this.maxRequests = maxRequests;
        this.window = Duration.ofSeconds(windowSeconds);
    }

    @Override
    public void check(String bidderId) {
        if (!isAllowed(bidderId)) {
            throw new BidRateLimitExceededException("Bid rate limit exceeded. Try again in a few seconds.");
        }
    }

    private boolean isAllowed(String bidderId) {
        try {
            var allowed = redis.execute(SLIDING_WINDOW, List.of(KEY_PREFIX + bidderId),
                    String.valueOf(window.toMillis()), String.valueOf(maxRequests), UUID.randomUUID().toString());
            return allowed == 1;
        } catch (DataAccessException ex) {
            // O limite evita abuso, mas não decide quem vence. Parar todos os lances seria pior do que ficar sem ele.
            log.warn("Rate limit skipped, Redis is unavailable: {}", ex.getMessage());
            return true;
        }
    }
}
