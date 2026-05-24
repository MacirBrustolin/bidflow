package com.bidflow.auction.client;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Component
public class BidClient {

    private final RestClient restClient;

    public BidClient(@Value("${bidflow.bid-service.base-url}") String baseUrl) {
        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .build();
    }

    public Optional<LeaderBid> findLeader(UUID auctionId, String bearerToken) {
        try {
            var leader = restClient.get()
                    .uri("/bids/leader?auctionId={auctionId}", auctionId)
                    .header(HttpHeaders.AUTHORIZATION, bearerToken)
                    .retrieve()
                    .body(LeaderBid.class);
            return Optional.ofNullable(leader);
        } catch (Exception ex) {
            return Optional.empty();
        }
    }

    public record LeaderBid(
            UUID id,
            UUID auctionId,
            String bidderId,
            BigDecimal amount,
            Instant placedAt
    ) {
    }
}
