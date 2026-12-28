package com.bidflow.apigateway;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/**
 * Sobe o gateway com uma rota apontando para um servidor falso, que anota o que recebeu.
 * Assim dá para testar o que chega ao serviço de destino, e não só a resposta ao cliente.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "spring.config.import=",
                "spring.cloud.config.enabled=false",
                // O login OAuth2 consulta o Keycloak ao iniciar, e aqui não há Keycloak.
                "spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.security.oauth2.client.reactive.ReactiveOAuth2ClientAutoConfiguration"
        }
)
class GatewayRoutingTest {

    private record ReceivedRequest(String path, String authorization, String correlationId) {
    }

    private static final List<ReceivedRequest> received = new CopyOnWriteArrayList<>();
    private static HttpServer downstream;

    @Autowired
    WebTestClient client;

    @MockitoBean
    ReactiveJwtDecoder jwtDecoder;

    @DynamicPropertySource
    static void routeToFakeService(DynamicPropertyRegistry registry) throws IOException {
        downstream = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        downstream.createContext("/", exchange -> {
            var headers = exchange.getRequestHeaders();
            received.add(new ReceivedRequest(
                    exchange.getRequestURI().getPath(),
                    headers.getFirst("Authorization"),
                    headers.getFirst("X-Correlation-Id")
            ));
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
        });
        downstream.start();

        registry.add("spring.cloud.gateway.routes[0].id", () -> "auction-service");
        registry.add("spring.cloud.gateway.routes[0].uri", () -> "http://127.0.0.1:" + downstream.getAddress().getPort());
        registry.add("spring.cloud.gateway.routes[0].predicates[0]", () -> "Path=/api/auctions/**");
        registry.add("spring.cloud.gateway.routes[0].filters[0]", () -> "StripPrefix=1");
    }

    @AfterAll
    static void stopFakeService() {
        downstream.stop(0);
    }

    @BeforeEach
    void setUp() {
        received.clear();
        when(jwtDecoder.decode("valid-token")).thenReturn(Mono.just(
                Jwt.withTokenValue("valid-token").header("alg", "none").subject("seller-1").build()
        ));
    }

    @Test
    void rejectsPrivateRouteWithoutTokenBeforeReachingTheService() {
        client.post().uri("/api/auctions").exchange().expectStatus().isUnauthorized();

        assertThat(received).isEmpty();
    }

    @Test
    void letsGuestsReadEndedAuctions() {
        client.get().uri("/api/auctions/public").exchange().expectStatus().isNoContent();

        assertThat(received).extracting(ReceivedRequest::path).containsExactly("/auctions/public");
    }

    @Test
    void forwardsAuthenticatedRequestExactlyOnceWithTokenAndCorrelationId() {
        client.post().uri("/api/auctions")
                .header("Authorization", "Bearer valid-token")
                .exchange()
                .expectStatus().isNoContent()
                .expectHeader().exists("X-Correlation-Id");

        assertThat(received).singleElement().satisfies(request -> {
            assertThat(request.path()).isEqualTo("/auctions");
            assertThat(request.authorization()).isEqualTo("Bearer valid-token");
            assertThat(request.correlationId()).isNotBlank();
        });
    }
}
