package com.bidflow.bid.client;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

@Component
public class AuctionClient {

    private final RestClient restClient;

    public AuctionClient(@Value("${bidflow.auction-service.base-url}") String baseUrl) {
        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .build();
    }

    public AuctionSnapshot getAuction(UUID auctionId, String bearerToken) {
        try {
            return restClient.get()
                    .uri("/auctions/{id}", auctionId)
                    .header(HttpHeaders.AUTHORIZATION, bearerToken)
                    .retrieve()
                    .body(AuctionSnapshot.class);
        } catch (Exception ex) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Unable to load auction", ex);
        }
    }

    public record AuctionSnapshot(
            UUID id,
            String sellerId,
            String status,
            BigDecimal currentPrice
    ) {
        public boolean isLive() {
            return "LIVE".equals(status);
        }
    }
}
