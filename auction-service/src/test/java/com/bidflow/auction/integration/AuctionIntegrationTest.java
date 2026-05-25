package com.bidflow.auction.integration;

import com.bidflow.auction.domain.events.AuctionEvent;
import com.bidflow.auction.presentation.dto.CreateAuctionRequest;
import com.bidflow.auction.repository.AuctionRepository;
import com.bidflow.auction.service.AuctionService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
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
    AuctionService auctionService;
    @Autowired
    ObjectMapper objectMapper;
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

    @Test
    void createStartAndAcceptBid_enforcesMinimumIncrement() throws Exception {
        var createResponse = mockMvc.perform(post("/auctions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Integration watch",
                                  "description": "Test lot",
                                  "startingPrice": 100.00,
                                  "minBidIncrement": 10.00
                                }
                                """)
                        .header("Authorization", "Bearer seller")
                        .with(sellerAuth()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andReturn();

        var auctionId = objectMapper.readTree(createResponse.getResponse().getContentAsString())
                .get("id")
                .asText();

        mockMvc.perform(post("/auctions/{id}/start", auctionId).with(sellerAuth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("LIVE"));

        mockMvc.perform(post("/auctions/{id}/accept-bid", auctionId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\": 105.00}")
                        .header("Authorization", "Bearer bidder")
                        .with(bidderAuth()))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/auctions/{id}/accept-bid", auctionId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\": 110.00}")
                        .header("Authorization", "Bearer bidder")
                        .with(bidderAuth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentPrice").value(110.00))
                .andExpect(jsonPath("$.leadingBidderId").value("bidder-1"));
    }

    @Test
    void endExpiredAuctions_closesLiveAuctionPastEndsAt() {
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

        var closed = auctionService.endExpiredAuctions();

        assertThat(closed).isEqualTo(1);
        assertThat(auctionRepository.findById(auction.getId()).orElseThrow().getStatus().name())
                .isEqualTo("ENDED");
    }
}
