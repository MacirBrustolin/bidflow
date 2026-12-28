package com.bidflow.notification.websocket;

import com.bidflow.notification.config.RedisPubSubConfig;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.net.ServerSocket;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

/** Cada contexto do Spring faz o papel de uma réplica, com as suas próprias conexões WebSocket. */
@Testcontainers(disabledWithoutDocker = true)
class LiveMessageRelayTest {

    @Container
    static GenericContainer<?> redis = new GenericContainer<>("redis:8.2-alpine").withExposedPorts(6379);

    private final List<ConfigurableApplicationContext> replicas = new ArrayList<>();

    @AfterEach
    void stopReplicas() {
        replicas.forEach(ConfigurableApplicationContext::close);
    }

    @Test
    void oAvisoDeUmaPessoaChegaATodasAsReplicas_umaVezEmCadaUma() {
        var replicaA = replica(redis.getHost(), redis.getFirstMappedPort());
        var replicaB = replica(redis.getHost(), redis.getFirstMappedPort());

        relay(replicaA).sendToUser("ana", "/queue/notifications", Map.of("type", "USER_NOTIFICATION"));

        for (var replica : List.of(replicaA, replicaB)) {
            verify(webSocket(replica), timeout(5000).times(1))
                    .convertAndSendToUser(eq("ana"), eq("/queue/notifications"), any(Object.class));
        }
    }

    @Test
    void aMensagemDoLeilaoChegaComOMesmoJson() throws Exception {
        var replicaA = replica(redis.getHost(), redis.getFirstMappedPort());
        var replicaB = replica(redis.getHost(), redis.getFirstMappedPort());
        var auctionId = UUID.randomUUID();
        var payload = Map.of("amount", new BigDecimal("150.50"), "at", Instant.parse("2026-01-02T03:04:05Z"));

        new AuctionNotificationBroadcaster(relay(replicaA)).broadcast(auctionId, "BID_PLACED", payload);

        var sent = ArgumentCaptor.forClass(Object.class);
        verify(webSocket(replicaB), timeout(5000)).convertAndSend(eq("/topic/auctions/" + auctionId), sent.capture());
        JsonNode json = replicaB.getBean(ObjectMapper.class).valueToTree(sent.getValue());
        assertThat(json.path("type").asText()).isEqualTo("BID_PLACED");
        assertThat(json.path("payload").path("amount").decimalValue()).isEqualByComparingTo("150.50");
        assertThat(json.path("payload").path("at").asText()).isEqualTo("2026-01-02T03:04:05Z");
    }

    @Test
    void semORedis_aReplicaIniciaEAvisaQuemEstaConectadoNela() {
        var replica = replica("localhost", 1);

        relay(replica).sendToUser("ana", "/queue/notifications", Map.of("type", "USER_NOTIFICATION"));

        verify(webSocket(replica)).convertAndSendToUser(eq("ana"), eq("/queue/notifications"), any(Object.class));
    }

    @Test
    void quandoORedisSoFicaProntoDepois_aReplicaPassaAOuvir() throws Exception {
        int port;
        try (var free = new ServerSocket(0)) {
            port = free.getLocalPort();
        }
        var replica = replica("localhost", port);

        try (var late = new GenericContainer<>("redis:8.2-alpine")) {
            late.setPortBindings(List.of(port + ":6379"));
            late.start();

            await().atMost(Duration.ofSeconds(20)).until(() -> replica.getBean(RedisMessageListenerContainer.class).isListening());
        }
    }

    private ConfigurableApplicationContext replica(String redisHost, int redisPort) {
        var context = new SpringApplicationBuilder(Replica.class).run(
                "--spring.main.web-application-type=none", "--spring.cloud.config.enabled=false",
                "--spring.data.redis.host=" + redisHost, "--spring.data.redis.port=" + redisPort);
        replicas.add(context);
        return context;
    }

    private static LiveMessageRelay relay(ConfigurableApplicationContext replica) {
        return replica.getBean(LiveMessageRelay.class);
    }

    private static SimpMessagingTemplate webSocket(ConfigurableApplicationContext replica) {
        return replica.getBean(SimpMessagingTemplate.class);
    }

    @Configuration(proxyBeanMethods = false)
    @ImportAutoConfiguration({JacksonAutoConfiguration.class, RedisAutoConfiguration.class})
    @Import({RedisPubSubConfig.class, LiveMessageRelay.class})
    static class Replica {

        @Bean
        SimpMessagingTemplate simpMessagingTemplate() {
            return mock(SimpMessagingTemplate.class);
        }
    }
}
