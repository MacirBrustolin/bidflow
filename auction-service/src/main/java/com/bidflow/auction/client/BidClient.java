package com.bidflow.auction.client;

import com.bidflow.auction.config.CorrelationClientInterceptor;
import com.bidflow.auction.domain.dto.LeaderBid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.Optional;
import java.util.UUID;

@Component
public class BidClient {

    private final RestClient restClient;

    public BidClient(@Value("${bidflow.bid-service.base-url}") String baseUrl) {
        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .requestInterceptor(new CorrelationClientInterceptor())
                .build();
    }

    public Optional<LeaderBid> findLeader(final UUID auctionId, final String bearerToken) {
        try {
            final LeaderBid leader = restClient.get()
                    .uri("/bids/leader?auctionId={auctionId}", auctionId)
                    .header(HttpHeaders.AUTHORIZATION, bearerToken)
                    .retrieve()
                    .body(LeaderBid.class);
            return Optional.ofNullable(leader);
        } catch (Exception ex) {
            return Optional.empty();
        }
    }
}
