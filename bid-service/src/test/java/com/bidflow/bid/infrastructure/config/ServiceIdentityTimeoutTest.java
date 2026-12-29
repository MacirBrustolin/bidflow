package com.bidflow.bid.infrastructure.config;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.client.InMemoryOAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

class ServiceIdentityTimeoutTest {

    private final CountDownLatch testFinished = new CountDownLatch(1);
    private HttpServer server;
    private String url;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.start();
        url = "http://localhost:" + server.getAddress().getPort();
    }

    @AfterEach
    void stopServer() {
        testFinished.countDown();
        server.stop(0);
    }

    @Test
    void quandoOKeycloakNaoResponde_desisteDoTokenEmVezDeEsperarParaSempre() {
        server.createContext("/token", exchange -> {
            try {
                testFinished.await();
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
        });
        var registrations = new InMemoryClientRegistrationRepository(ClientRegistration.withRegistrationId("bid-service")
                .authorizationGrantType(AuthorizationGrantType.CLIENT_CREDENTIALS)
                .clientId("bid-service").clientSecret("segredo").tokenUri(url + "/token").build());
        var timeouts = new HttpTimeoutConfig()
                .requestFactoryWithTimeouts(Duration.ofMillis(200), Duration.ofMillis(300));
        var client = RestClient.builder().requestInterceptor(new ServiceIdentityConfig().serviceTokenInterceptor(
                registrations, new InMemoryOAuth2AuthorizedClientService(registrations), timeouts)).build();

        assertTimeoutPreemptively(Duration.ofSeconds(5), () ->
                assertThatThrownBy(() -> client.get().uri(url + "/leilao").retrieve().toBodilessEntity())
                        .hasStackTraceContaining("timed out"));
    }
}
