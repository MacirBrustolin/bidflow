package com.bidflow.auction.integration;

import com.bidflow.auction.domain.events.AuctionEvent;
import com.bidflow.auction.presentation.dto.CreateAuctionRequest;
import com.bidflow.auction.repository.AuctionOrderRepository;
import com.bidflow.auction.repository.AuctionRepository;
import com.bidflow.auction.service.AuctionExpiryScheduler;
import com.bidflow.auction.service.AuctionService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("integration-test")
@Import(IntegrationTestJwtConfig.class)
@Testcontainers(disabledWithoutDocker = true)
class AuctionIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");
    @Autowired
    MockMvc mockMvc;
    @Autowired
    AuctionRepository auctionRepository;
    @Autowired
    AuctionOrderRepository orderRepository;
    @Autowired
    AuctionService auctionService;
    @MockitoBean
    KafkaTemplate<String, AuctionEvent> kafkaTemplate;

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    private static SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor sellerAuth() {
        return jwt().jwt(sellerJwt()).authorities(new SimpleGrantedAuthority("ROLE_SELLER"));
    }

    private static SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor bidderAuth() {
        return jwt().jwt(bidderJwt()).authorities(new SimpleGrantedAuthority("ROLE_BIDDER"));
    }

    private static Jwt sellerJwt() {
        return Jwt.withTokenValue("seller")
                .header("alg", "none")
                .subject("seller-1")
                .claim("realm_access", Map.of("roles", List.of("SELLER")))
                .build();
    }

    private static Jwt bidderJwt() {
        return Jwt.withTokenValue("bidder")
                .header("alg", "none")
                .subject("bidder-1")
                .claim("realm_access", Map.of("roles", List.of("BIDDER")))
                .build();
    }

    private static SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor serviceAuth() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_INTERNAL_SERVICE"));
    }

    private UUID liveAuction() {
        var auction = auctionService.create(
                new CreateAuctionRequest(
                        "Integration watch", null, new BigDecimal("100.00"), new BigDecimal("10.00"), null, null),
                "seller-1",
                "seller1"
        );
        return auctionService.start(auction.getId(), sellerJwt()).getId();
    }

    private BigDecimal currentPrice(UUID auctionId) {
        return auctionRepository.findById(auctionId).orElseThrow().getCurrentPrice();
    }

    @Test
    void acceptBid_enforcesMinimumIncrement() throws Exception {
        var auctionId = liveAuction();

        mockMvc.perform(post("/auctions/{id}/accept-bid", auctionId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\": 105.00, \"bidderId\": \"bidder-1\"}")
                        .with(serviceAuth()))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/auctions/{id}/accept-bid", auctionId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\": 110.00, \"bidderId\": \"bidder-1\"}")
                        .with(serviceAuth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").isNotEmpty());

        assertThat(currentPrice(auctionId)).isEqualByComparingTo("110.00");
    }

    /**
     * O cabeçalho era a única proteção da rota, e qualquer pessoa pode enviá-lo.
     */
    @ParameterizedTest
    @ValueSource(strings = {"accept-bid", "accept-bid-system"})
    void umUsuarioNaoAceitaLanceEmNomeDeOutro(String route) throws Exception {
        var auctionId = liveAuction();

        mockMvc.perform(post("/auctions/{id}/" + route, auctionId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\": 900.00, \"bidderId\": \"vitima\"}")
                        .header("X-Bidflow-Internal-Service", "bid-service")
                        .with(bidderAuth()))
                .andExpect(status().is4xxClientError());

        assertThat(currentPrice(auctionId)).isEqualByComparingTo("100.00");
    }

    @Test
    void asRotasInternasExigemAIdentidadeDeUmServico() throws Exception {
        var auctionId = liveAuction();

        mockMvc.perform(get("/auctions/{id}/snapshot-system", auctionId)
                        .header("X-Bidflow-Internal-Service", "bid-service"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/auctions/{id}/snapshot-system", auctionId).with(bidderAuth()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/auctions/{id}/snapshot-system", auctionId).with(serviceAuth()))
                .andExpect(status().isOk());
    }

    @Test
    void expiryScheduler_closesLiveAuctionPastEndsAt() {
        var auction = auctionService.create(
                new CreateAuctionRequest(
                        "Timed lot",
                        null,
                        new BigDecimal("50.00"),
                        new BigDecimal("1.00"),
                        null,
                        Instant.now().plus(1, ChronoUnit.HOURS)
                ),
                "seller-1",
                "seller1"
        );
        auction = auctionService.start(auction.getId(), sellerJwt());
        var managed = auctionRepository.findById(auction.getId()).orElseThrow();
        managed.setEndsAt(Instant.now().minus(1, ChronoUnit.SECONDS));
        auctionRepository.save(managed);

        new AuctionExpiryScheduler(auctionService).closeExpiredAuctions();

        assertThat(auctionRepository.findById(auction.getId()).orElseThrow().getStatus().name())
                .isEqualTo("ENDED");
    }

    @Test
    void oPedidoSoAbreParaQuemParticipaDele() throws Exception {
        var auctionId = liveAuction();
        auctionService.acceptBid(auctionId, UUID.randomUUID(), new BigDecimal("110.00"), "bidder-1", "nome");
        mockMvc.perform(post("/auctions/{id}/end", auctionId).header("Authorization", "Bearer seller").with(sellerAuth()))
                .andExpect(status().isOk());
        var orderId = orderRepository.findByAuctionId(auctionId).orElseThrow().getId();

        mockMvc.perform(get("/orders/{id}", orderId).with(bidderAuth())).andExpect(status().isOk());
        mockMvc.perform(get("/orders/{id}", orderId).with(sellerAuth())).andExpect(status().isOk());
        mockMvc.perform(get("/orders/{id}", orderId).with(userAuth("admin-1", "ADMIN"))).andExpect(status().isOk());
        mockMvc.perform(get("/orders/{id}", orderId).with(userAuth("curioso", "BIDDER"))).andExpect(status().isForbidden());
    }

    private static SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor userAuth(String subject, String role) {
        return jwt().jwt(token -> token.subject(subject).claim("realm_access", Map.of("roles", List.of(role))));
    }
}
