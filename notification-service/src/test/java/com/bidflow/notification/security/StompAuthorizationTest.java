package com.bidflow.notification.security;

import com.bidflow.notification.domain.UserNotification;
import com.bidflow.notification.websocket.AuctionNotificationBroadcaster;
import com.bidflow.notification.websocket.UserNotificationBroadcaster;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.messaging.converter.StringMessageConverter;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.lang.reflect.Type;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * Conecta clientes de verdade ao WebSocket. O nome do usuário vai no lugar do token.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.config.import=",
        "spring.cloud.config.enabled=false",
        "spring.kafka.bootstrap-servers=localhost:1",
        "logging.level.org.apache.kafka=OFF"
})
@Testcontainers(disabledWithoutDocker = true)
class StompAuthorizationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @LocalServerPort
    int port;
    @MockitoBean
    JwtDecoder jwtDecoder;
    @Autowired
    UserNotificationBroadcaster userBroadcaster;
    @Autowired
    AuctionNotificationBroadcaster auctionBroadcaster;

    private final UUID auctionId = UUID.randomUUID();
    private final List<StompSession> sessions = new ArrayList<>();

    @BeforeEach
    void tokenIsTheUserName() {
        when(jwtDecoder.decode(any())).thenAnswer(call ->
                Jwt.withTokenValue("t").header("alg", "none").subject(call.getArgument(0)).build());
    }

    @AfterEach
    void disconnect() {
        sessions.stream().filter(StompSession::isConnected).forEach(StompSession::disconnect);
    }

    private StompSession connect(String user) throws Exception {
        var client = new WebSocketStompClient(new StandardWebSocketClient());
        client.setMessageConverter(new AnyTextConverter());
        var headers = new StompHeaders();
        headers.add("Authorization", "Bearer " + user);
        var session = client.connectAsync("ws://localhost:" + port + "/ws/websocket", new WebSocketHttpHeaders(), headers,
                new StompSessionHandlerAdapter() {
                }).get(10, TimeUnit.SECONDS);
        sessions.add(session);
        return session;
    }

    private static List<String> subscribe(StompSession session, String destination) {
        var received = new CopyOnWriteArrayList<String>();
        session.subscribe(destination, new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return String.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                received.add((String) payload);
            }
        });
        return received;
    }

    private void notifyVictim() {
        userBroadcaster.push(UserNotification.create("vitima", "OUTBID", "aviso privado", "texto", auctionId, null));
    }

    @Test
    void cadaUsuarioRecebeSoOsPropriosAvisos() throws Exception {
        var victim = subscribe(connect("vitima"), "/user/queue/notifications");
        var other = subscribe(connect("outra"), "/user/queue/notifications");

        // Repete o envio porque a assinatura leva um instante para valer
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            notifyVictim();
            assertThat(victim).isNotEmpty();
        });

        assertThat(victim.getFirst()).contains("aviso privado");
        assertThat(other).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/topic/users.vitima", "/user/vitima/queue/notifications", "/topic/**", "/queue/**"})
    void ninguemAssinaOsAvisosDeOutraPessoa(String destination) throws Exception {
        var attacker = connect("atacante");
        var received = subscribe(attacker, destination);

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            notifyVictim();
            assertThat(attacker.isConnected()).as("conexão encerrada").isFalse();
        });

        assertThat(received).isEmpty();
    }

    @Test
    void todosAcompanhamOLeilao_masNinguemPublicaNele() throws Exception {
        var destination = "/topic/auctions/" + auctionId;
        var received = subscribe(connect("vitima"), destination);
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            auctionBroadcaster.broadcast(auctionId, "BID_PLACED", Map.of());
            assertThat(received).isNotEmpty();
        });

        var attacker = connect("atacante");
        attacker.send(destination, "{\"type\":\"FORJADA\"}");

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(attacker.isConnected()).isFalse());
        assertThat(received).noneMatch(message -> message.contains("FORJADA"));
    }

    /**
     * O servidor responde em JSON, e aqui basta o texto.
     */
    private static class AnyTextConverter extends StringMessageConverter {
        @Override
        protected boolean supportsMimeType(org.springframework.messaging.MessageHeaders headers) {
            return true;
        }
    }
}
