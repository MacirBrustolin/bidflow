package com.bidflow.bid.infrastructure.auction;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.ClientHttpRequestFactorySettings;
import org.springframework.security.oauth2.client.web.client.OAuth2ClientHttpRequestInterceptor;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class AuctionServiceAdapterTest {

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    @Test
    void enviaOIdDeCorrelacaoAoOutroServico() throws IOException {
        var received = new AtomicReference<String>();
        var server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/", exchange -> {
            received.set(exchange.getRequestHeaders().getFirst("X-Correlation-Id"));
            var body = "{}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        try {
            MDC.put("correlationId", "requisicao-1");

            new AuctionServiceAdapter(
                    "http://localhost:" + server.getAddress().getPort(),
                ClientHttpRequestFactoryBuilder.detect().build(ClientHttpRequestFactorySettings.defaults()
                        .withConnectTimeout(Duration.ofSeconds(1)).withReadTimeout(Duration.ofSeconds(1))),
                    new OAuth2ClientHttpRequestInterceptor(request -> null)
            ).getPublicAuction(UUID.randomUUID());

            assertThat(received).hasValue("requisicao-1");
        } finally {
            server.stop(0);
        }
    }
}
