package com.bidflow.bid.infrastructure.ratelimit;

import com.bidflow.bid.domain.exception.BidRateLimitExceededException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;

/** Usa um Redis de verdade, porque a contagem é feita dentro dele. Cada limiter faz o papel de uma réplica. */
@Testcontainers(disabledWithoutDocker = true)
class RedisBidRateLimiterTest {

    @Container
    static GenericContainer<?> redis = new GenericContainer<>("redis:8.2-alpine").withExposedPorts(6379);

    private final List<LettuceConnectionFactory> connections = new ArrayList<>();

    @AfterEach
    void closeConnections() {
        connections.forEach(LettuceConnectionFactory::destroy);
    }

    @Test
    void duasReplicasContamJuntas() {
        var replicaA = replica(3, 60);
        var replicaB = replica(3, 60);

        assertThat(List.of(
                allows(replicaA, "ana"), allows(replicaB, "ana"), allows(replicaA, "ana"), allows(replicaB, "ana")))
                .containsExactly(true, true, true, false);
        assertThat(allows(replicaB, "bia")).as("cada pessoa tem o seu limite").isTrue();
    }

    @Test
    void pedidosSimultaneosNaoPassamDoLimite() throws Exception {
        var replicas = List.of(replica(10, 60), replica(10, 60));
        var requests = new ArrayList<Callable<Boolean>>();
        for (int i = 0; i < 50; i++) {
            var replica = replicas.get(i % 2);
            requests.add(() -> allows(replica, "corrida"));
        }

        int allowed = 0;
        try (var threads = Executors.newFixedThreadPool(16)) {
            for (var result : threads.invokeAll(requests)) {
                if (result.get()) {
                    allowed++;
                }
            }
        }

        assertThat(allowed).isEqualTo(10);
    }

    @Test
    void aJanelaDesliza() throws Exception {
        var limiter = replica(1, 1);
        assertThat(allows(limiter, "caio")).isTrue();
        assertThat(allows(limiter, "caio")).isFalse();

        Thread.sleep(1100);

        assertThat(allows(limiter, "caio")).isTrue();
    }

    @Test
    void semORedis_oLanceSegue() {
        var limiter = new RedisBidRateLimiter(connect("localhost", 1), 1, 60);

        assertThat(allows(limiter, "ana")).isTrue();
        assertThat(allows(limiter, "ana")).isTrue();
    }

    private RedisBidRateLimiter replica(int maxRequests, int windowSeconds) {
        return new RedisBidRateLimiter(connect(redis.getHost(), redis.getFirstMappedPort()), maxRequests, windowSeconds);
    }

    private StringRedisTemplate connect(String host, int port) {
        var factory = new LettuceConnectionFactory(new RedisStandaloneConfiguration(host, port),
                LettuceClientConfiguration.builder().commandTimeout(Duration.ofSeconds(5)).build());
        factory.afterPropertiesSet();
        factory.start();
        connections.add(factory);
        return new StringRedisTemplate(factory);
    }

    private static boolean allows(RedisBidRateLimiter limiter, String bidderId) {
        try {
            limiter.check(bidderId);
            return true;
        } catch (BidRateLimitExceededException refused) {
            return false;
        }
    }
}
