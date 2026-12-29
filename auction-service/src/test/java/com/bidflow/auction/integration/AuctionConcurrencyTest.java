package com.bidflow.auction.integration;

import com.bidflow.auction.domain.events.AuctionEvent;
import com.bidflow.auction.presentation.dto.CreateAuctionRequest;
import com.bidflow.auction.repository.AuctionOrderRepository;
import com.bidflow.auction.repository.AuctionRepository;
import com.bidflow.auction.service.AuctionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.server.ResponseStatusException;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Usa um Postgres de verdade: é ele quem decide a ordem entre duas transações na mesma linha.
 */
@SpringBootTest
@ActiveProfiles("integration-test")
@Import(IntegrationTestJwtConfig.class)
@Testcontainers(disabledWithoutDocker = true)
class AuctionConcurrencyTest {

    private static final Jwt SELLER = Jwt.withTokenValue("seller")
            .header("alg", "none")
            .subject("seller-1")
            .claim("realm_access", Map.of("roles", List.of("SELLER")))
            .build();

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    AuctionService auctionService;
    @Autowired
    AuctionRepository auctionRepository;
    @Autowired
    AuctionOrderRepository orderRepository;
    @MockitoBean
    KafkaTemplate<String, AuctionEvent> kafkaTemplate;

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    private UUID liveAuction() {
        var auction = auctionService.create(
                new CreateAuctionRequest("Corrida", null, new BigDecimal("100"), new BigDecimal("10"), null, null),
                "seller-1",
                "seller1"
        );
        return auctionService.start(auction.getId(), SELLER).getId();
    }

    @Test
    void oEncerramentoAutomaticoInformaQuemVenceuEComQualLance() {
        var auctionId = liveAuction();
        var winningBid = UUID.randomUUID();
        auctionService.acceptBid(auctionId, UUID.randomUUID(), new BigDecimal("200"), "id-1", "ana");
        auctionService.acceptBid(auctionId, winningBid, new BigDecimal("300"), "id-2", "bia");
        var auction = auctionRepository.findById(auctionId).orElseThrow();
        auction.setEndsAt(Instant.now().minusSeconds(1));
        auctionRepository.save(auction);

        assertThat(auctionService.endExpired(auctionId)).isTrue();

        assertWinner(auctionId, winningBid, "id-2", "bia");
    }

    @Test
    void oEncerramentoPeloVendedorInformaOMesmo() {
        var auctionId = liveAuction();
        var winningBid = UUID.randomUUID();
        auctionService.acceptBid(auctionId, winningBid, new BigDecimal("200"), "id-1", "ana");

        auctionService.end(auctionId, SELLER);

        assertWinner(auctionId, winningBid, "id-1", "ana");
    }

    private void assertWinner(UUID auctionId, UUID bidId, String bidderId, String username) {
        var auction = auctionRepository.findById(auctionId).orElseThrow();
        assertThat(auction.getWinningBidId()).isEqualTo(bidId);
        assertThat(auction.getWinningBidderId()).isEqualTo(bidderId);
        var order = orderRepository.findByAuctionId(auctionId).orElseThrow();
        assertThat(order.getBuyerId()).isEqualTo(bidderId);
        assertThat(order.getBuyerUsername()).isEqualTo(username);
        assertThat(order.getAmount()).isEqualByComparingTo(auction.getCurrentPrice());
    }

    @Test
    void lancesSimultaneosRespeitamOIncrementoMinimo() throws Exception {
        var auctionId = liveAuction();
        var together = new CyclicBarrier(8);
        var accepted = new ArrayList<BigDecimal>();

        // De 110 a 117: qualquer um serve como primeiro lance, e depois dele o próximo precisa ser de pelo menos 120
        try (var threads = Executors.newFixedThreadPool(8)) {
            var results = new ArrayList<Future<BigDecimal>>();
            for (int i = 0; i < 8; i++) {
                var amount = new BigDecimal(110 + i);
                results.add(threads.submit(() -> {
                    together.await();
                    try {
                        auctionService.acceptBid(auctionId, UUID.randomUUID(), amount, "bidder-" + amount, "nome");
                        return amount;
                    } catch (ResponseStatusException refused) {
                        return null;
                    }
                }));
            }
            for (var result : results) {
                if (result.get(20, TimeUnit.SECONDS) != null) {
                    accepted.add(result.get());
                }
            }
        }

        assertThat(accepted).hasSize(1);
        assertThat(auctionRepository.findById(auctionId).orElseThrow().getCurrentPrice())
                .isEqualByComparingTo(accepted.getFirst());
    }

    @Test
    void recusaLanceDepoisDoPrazoMesmoAntesDeATarefaEncerrar() {
        var auctionId = liveAuction();
        var auction = auctionRepository.findById(auctionId).orElseThrow();
        auction.setEndsAt(Instant.now().minusSeconds(3));
        auctionRepository.save(auction);

        assertThatThrownBy(() -> auctionService.acceptBid(auctionId, UUID.randomUUID(), new BigDecimal("300"), "atrasado", "nome"))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("ended");

        assertThat(auctionRepository.findById(auctionId).orElseThrow().getCurrentPrice()).isEqualByComparingTo("100");
    }

    /**
     * O bid-service repete o pedido quando fica sem resposta. O lance de 200 já foi superado, mas foi aceito.
     */
    @Test
    void repetirUmLanceAceito_devolveAMesmaRespostaSemMudarOLeilao() {
        var auctionId = liveAuction();
        var bidId = UUID.randomUUID();
        auctionService.acceptBid(auctionId, UUID.randomUUID(), new BigDecimal("150"), "bidder-1", "nome");
        var first = auctionService.acceptBid(auctionId, bidId, new BigDecimal("200"), "bidder-2", "nome");
        auctionService.acceptBid(auctionId, UUID.randomUUID(), new BigDecimal("300"), "bidder-3", "nome");

        var repeated = auctionService.acceptBid(auctionId, bidId, new BigDecimal("200"), "bidder-2", "nome");

        assertThat(repeated).isEqualTo(first);
        assertThat(repeated.previousLeaderId()).isEqualTo("bidder-1");
        var auction = auctionRepository.findById(auctionId).orElseThrow();
        assertThat(auction.getCurrentPrice()).isEqualByComparingTo("300");
        assertThat(auction.getLeadingBidderId()).isEqualTo("bidder-3");
    }
}
