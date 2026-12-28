package com.bidflow.bid.integration;

import com.bidflow.bid.infrastructure.messaging.BidPlacedEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.WireMock;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlMatching;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("integration-test")
@Import(IntegrationTestJwtConfig.class)
@Testcontainers(disabledWithoutDocker = true)
class BidPlaceIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    static WireMockServer wireMock = new WireMockServer(wireMockConfig().dynamicPort());

    @BeforeAll
    static void startWireMock() {
        wireMock.start();
    }

    @AfterAll
    static void stopWireMock() {
        wireMock.stop();
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("bidflow.auction-service.base-url", wireMock::baseUrl);
        registry.add("spring.security.oauth2.client.provider.keycloak.token-uri", () -> wireMock.baseUrl() + "/token");
    }

    @Autowired
    MockMvc mockMvc;

    @Autowired
    ObjectMapper objectMapper;

    @Autowired
    JdbcTemplate jdbc;

    @MockBean
    KafkaTemplate<String, BidPlacedEvent> kafkaTemplate;

    private UUID auctionId;

    @BeforeEach
    void setUp() {
        auctionId = UUID.randomUUID();
        wireMock.resetAll();
        wireMock.stubFor(
                WireMock.get(urlMatching("/auctions/.*/snapshot|/auctions/.*"))
                        .willReturn(aResponse()
                                .withStatus(200)
                                .withHeader("Content-Type", "application/json")
                                .withBody("""
                {
                  "id": "%s",
                  "sellerId": "seller-1",
                  "status": "LIVE",
                  "currentPrice": 100.00,
                  "minBidIncrement": 5.00,
                  "leadingBidderId": null,
                  "leadingBidderUsername": null,
                  "leadingBidderEmail": null,
                  "winningBidderId": null,
                  "title": "Auction title"
                }
            """.formatted(auctionId)))
        );
        wireMock.stubFor(WireMock.post("/token")
                .willReturn(WireMock.okJson("""
                        {"access_token": "token-do-bid-service", "token_type": "Bearer", "expires_in": 300}
                        """)));
        wireMock.stubFor(com.github.tomakehurst.wiremock.client.WireMock.post(urlMatching("/auctions/.*/accept-bid"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("""
                                {
                                  "id": "%s",
                                  "sellerId": "seller-1",
                                  "status": "LIVE",
                                  "currentPrice": 125.00,
                                  "leadingBidderId": "bidder-1",
                                  "winningBidderId": null
                                }
                                """.formatted(auctionId))));
    }

    @Test
    void place_persistsBidWhenAuctionAccepts() throws Exception {
        mockMvc.perform(post("/bids")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer bidder")
                        .header("Idempotency-Key", "integration-key-1")
                        .content("""
                                {"auctionId": "%s", "amount": 125.00}
                                """.formatted(auctionId))
                        .with(bidderAuth()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.amount").value(125.00))
                .andExpect(jsonPath("$.bidderId").value("bidder-1"));
    }

    /**
     * O lance é aceito em nome do serviço, que informa quem é o autor. O token do usuário não abre essa rota.
     */
    @Test
    void aceitaOLanceComAIdentidadeDoServico() throws Exception {
        mockMvc.perform(post("/bids")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer bidder")
                        .content("""
                                {"auctionId": "%s", "amount": 125.00}
                                """.formatted(auctionId))
                        .with(bidderAuth()))
                .andExpect(status().isCreated());

        wireMock.verify(1, postRequestedFor(urlMatching("/auctions/.*/accept-bid"))
                .withHeader("Authorization", WireMock.equalTo("Bearer token-do-bid-service"))
                .withRequestBody(WireMock.matchingJsonPath("$.bidderId", WireMock.equalTo("bidder-1"))));
        wireMock.verify(WireMock.getRequestedFor(urlMatching("/auctions/.*/snapshot-system"))
                .withHeader("Authorization", WireMock.equalTo("Bearer token-do-bid-service")));
    }

    /**
     * O evento vai para o Kafka e de lá para a tela de todos que acompanham o leilão.
     */
    @Test
    void oEventoDoLanceNaoLevaOEmail() throws Exception {
        mockMvc.perform(post("/bids")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer bidder")
                        .content("""
                                {"auctionId": "%s", "amount": 125.00}
                                """.formatted(auctionId))
                        .with(bidderAuth()))
                .andExpect(status().isCreated());

        var payload = jdbc.queryForObject(
                "select payload from outbox_messages where message_key = ?", String.class, auctionId.toString());
        assertThat(payload).contains("bidder-1").doesNotContain("@");
    }

    @Test
    void place_replaysIdempotentRequest() throws Exception {
        mockMvc.perform(post("/bids")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer bidder")
                        .header("Idempotency-Key", "integration-key-2")
                        .content("""
                                {"auctionId": "%s", "amount": 130.00}
                                """.formatted(auctionId))
                        .with(bidderAuth()))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/bids")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer bidder")
                        .header("Idempotency-Key", "integration-key-2")
                        .content("""
                                {"auctionId": "%s", "amount": 130.00}
                                """.formatted(auctionId))
                        .with(bidderAuth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amount").value(130.00));

        wireMock.verify(1, postRequestedFor(urlMatching("/auctions/.*/accept-bid")));
    }

    /**
     * O leilão já aceitou o lance do usuário. Se depois ele recusa o lance automático de outra pessoa, o primeiro continua valendo.
     */
    @Test
    void quandoOLanceAutomaticoERecusado_oLanceDoUsuarioContinuaGravado() throws Exception {
        jdbc.update("insert into proxy_bids (auction_id, bidder_id, max_amount, updated_at) values (?, 'bidder-2', 200, now())",
                auctionId);
        wireMock.stubFor(WireMock.post(urlMatching("/auctions/.*/accept-bid"))
                .withRequestBody(WireMock.matchingJsonPath("$.bidderId", WireMock.equalTo("bidder-1")))
                .inScenario("leilão").willSetStateTo("lance aceito")
                .willReturn(WireMock.okJson("{}")));
        wireMock.stubFor(WireMock.get(urlMatching("/auctions/.*/snapshot-system"))
                .inScenario("leilão").whenScenarioStateIs("lance aceito")
                .willReturn(WireMock.okJson("""
                        {"status": "LIVE", "currentPrice": 125.00, "minBidIncrement": 5.00, "leadingBidderId": "bidder-1"}
                        """)));
        // Como se outro lance tivesse chegado primeiro
        wireMock.stubFor(WireMock.post(urlMatching("/auctions/.*/accept-bid"))
                .withRequestBody(WireMock.matchingJsonPath("$.bidderId", WireMock.equalTo("bidder-2")))
                .willReturn(WireMock.jsonResponse("""
                        {"message": "Bid must be at least 140.00"}
                        """, 409)));

        mockMvc.perform(post("/bids")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer bidder")
                        .content("""
                                {"auctionId": "%s", "amount": 125.00}
                                """.formatted(auctionId))
                        .with(bidderAuth()))
                .andExpect(status().isCreated());

        assertThat(jdbc.queryForList("select bidder_id from bids where auction_id = ?", String.class, auctionId))
                .containsExactly("bidder-1");
        wireMock.verify(2, postRequestedFor(urlMatching("/auctions/.*/accept-bid")));
    }

    private static SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor bidderAuth() {
        return jwt().jwt(bidderJwt()).authorities(new SimpleGrantedAuthority("ROLE_BIDDER"));
    }

    private static Jwt bidderJwt() {
        return Jwt.withTokenValue("bidder")
                .header("alg", "none")
                .subject("bidder-1")
                .claim("realm_access", Map.of("roles", List.of("BIDDER")))
                .build();
    }
}
