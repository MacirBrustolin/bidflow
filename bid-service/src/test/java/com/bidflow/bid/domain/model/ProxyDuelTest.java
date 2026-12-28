package com.bidflow.bid.domain.model;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ProxyDuelTest {

    private static final UUID AUCTION_ID = UUID.randomUUID();
    private static final Instant START = Instant.parse("2026-01-01T12:00:00Z");

    @Test
    void semOutroValorMaximo_cobreSoOMinimo() {
        assertThat(duel("ze", 200, 10, List.of(proxy("ana", 300, 0)))).containsExactly("ana 210");
    }

    @Test
    void oMaiorVence_umIncrementoAcimaDoSegundo() {
        assertThat(duel("ze", 100, 10, List.of(proxy("ana", 300, 0), proxy("bia", 500, 1), proxy("caio", 200, 2))))
                .containsExactly("bia 310");
    }

    @Test
    void oLiderDefendeOLugar() {
        assertThat(duel("bia", 100, 10, List.of(proxy("ana", 300, 0), proxy("bia", 500, 1))))
                .containsExactly("ana 300", "bia 310");
    }

    /** 300 menos o incremento, para o líder ainda poder responder dentro do limite dele. */
    @Test
    void noEmpate_venceQuemDefiniuPrimeiro() {
        assertThat(duel("ana", 100, 10, List.of(proxy("ana", 300, 0), proxy("bia", 300, 1))))
                .containsExactly("bia 290", "ana 300");
        assertThat(duel("bia", 100, 10, List.of(proxy("ana", 300, 0), proxy("bia", 300, 1))))
                .containsExactly("ana 300");
    }

    @Test
    void ninguemPagaMaisDoQueOMaximo() {
        assertThat(duel("ze", 100, 10, List.of(proxy("ana", 300, 0), proxy("bia", 305, 1))))
                .containsExactly("bia 305");
    }

    /** Em vez de escolher os números, sorteia milhares de disputas e confere o que precisa valer em todas. */
    @Test
    void emQualquerDisputa_terminaRapidoENinguemPassaDoLimite() {
        var random = new Random(42);
        for (int i = 0; i < 20_000; i++) {
            int price = 100 + random.nextInt(50);
            int increment = 1 + random.nextInt(20);
            var proxies = new ArrayList<ProxyBid>();
            for (int p = 0; p < random.nextInt(6); p++) {
                proxies.add(proxy("p" + p, 90 + random.nextInt(200), random.nextInt(5)));
            }
            var leader = random.nextBoolean() ? "ze" : "p" + random.nextInt(6);
            var scenario = "preço " + price + ", incremento " + increment + ", líder " + leader + ", " + proxies;

            var auction = auction(leader, price, increment);
            int bids = 0;
            for (var next = ProxyDuel.nextBid(auction, proxies); next.isPresent();
                 next = ProxyDuel.nextBid(auction, proxies)) {
                var bid = next.get();
                assertThat(bid.bidderId()).as(scenario).isNotEqualTo(auction.leadingBidderId());
                assertThat(bid.amount()).as(scenario).isBetween(auction.minimumNextBid(), maxOf(bid.bidderId(), proxies));
                auction = auction(bid.bidderId(), bid.amount().intValueExact(), increment);
                assertThat(++bids).as(scenario).isLessThanOrEqualTo(3);
            }

            // Quem sobra de fora não consegue cobrir o preço final
            var limit = auction.minimumNextBid();
            var winner = auction.leadingBidderId();
            assertThat(proxies).as(scenario)
                    .noneMatch(proxy -> !proxy.bidderId().equals(winner) && proxy.canPay(limit));
        }
    }

    private static BigDecimal maxOf(String bidder, List<ProxyBid> proxies) {
        return proxies.stream()
                .filter(proxy -> proxy.bidderId().equals(bidder))
                .map(ProxyBid::maxAmount)
                .max(Comparator.naturalOrder())
                .orElseThrow();
    }

    private static List<String> duel(String leader, int price, int increment, List<ProxyBid> proxies) {
        var bids = new ArrayList<String>();
        var auction = auction(leader, price, increment);
        for (var next = ProxyDuel.nextBid(auction, proxies); next.isPresent(); next = ProxyDuel.nextBid(auction, proxies)) {
            bids.add(next.get().bidderId() + " " + next.get().amount());
            auction = auction(next.get().bidderId(), next.get().amount().intValueExact(), increment);
        }
        return bids;
    }

    private static ProxyBid proxy(String bidder, int max, int minutes) {
        return new ProxyBid(AUCTION_ID, bidder, BigDecimal.valueOf(max), START.plusSeconds(60L * minutes));
    }

    private static Auction auction(String leader, int price, int increment) {
        return new Auction(AUCTION_ID, "vendedor", "Relógio", "LIVE", BigDecimal.valueOf(price),
                BigDecimal.valueOf(increment), leader, null);
    }
}
