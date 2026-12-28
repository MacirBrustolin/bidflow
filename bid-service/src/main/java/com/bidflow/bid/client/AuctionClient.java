package com.bidflow.bid.client;

import com.bidflow.bid.config.CorrelationClientInterceptor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.client.web.client.OAuth2ClientHttpRequestInterceptor;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

@Component
public class AuctionClient {

    private final RestClient restClient;
    /**
     * Para as rotas que só um serviço pode chamar: vai com o token do bid-service, e não com o do usuário.
     */
    private final RestClient internalRestClient;

    public AuctionClient(
            @Value("${bidflow.auction-service.base-url}") String baseUrl,
            OAuth2ClientHttpRequestInterceptor serviceTokenInterceptor
    ) {
        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .requestInterceptor(new CorrelationClientInterceptor())
                .build();
        this.internalRestClient = restClient.mutate()
                .requestInterceptor(serviceTokenInterceptor)
                .build();
    }

    public AuctionSnapshot getPublicEnded(UUID auctionId) {
        try {
            return restClient.get()
                    .uri("/auctions/public/{id}", auctionId)
                    .retrieve()
                    .body(AuctionSnapshot.class);
        } catch (RestClientResponseException ex) {
            throw toResponseStatus(ex);
        } catch (Exception ex) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Unable to load auction", ex);
        }
    }

    public AuctionSnapshot getAuction(UUID auctionId, String bearerToken) {
        try {
            return restClient.get()
                    .uri("/auctions/{id}", auctionId)
                    .header(HttpHeaders.AUTHORIZATION, bearerToken)
                    .retrieve()
                    .body(AuctionSnapshot.class);
        } catch (RestClientResponseException ex) {
            throw toResponseStatus(ex);
        } catch (Exception ex) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Unable to load auction", ex);
        }
    }

    public AuctionSnapshot getAuctionSystem(UUID auctionId) {
        try {
            return internalRestClient.get()
                    .uri("/auctions/{id}/snapshot-system", auctionId)
                    .retrieve()
                    .body(AuctionSnapshot.class);
        } catch (RestClientResponseException ex) {
            throw toResponseStatus(ex);
        } catch (Exception ex) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Unable to load auction snapshot", ex);
        }
    }

    public AuctionSnapshot acceptBid(UUID auctionId, BigDecimal amount, String bidderId) {
        try {
            return internalRestClient.post()
                    .uri("/auctions/{id}/accept-bid", auctionId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("amount", amount, "bidderId", bidderId))
                    .retrieve()
                    .body(AuctionSnapshot.class);
        } catch (RestClientResponseException ex) {
            throw toResponseStatus(ex);
        } catch (Exception ex) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Unable to accept bid on auction", ex);
        }
    }

    public record AuctionSnapshot(
            UUID id,
            String sellerId,
            String status,
            BigDecimal currentPrice,
            BigDecimal minBidIncrement,
            String leadingBidderId,
            String leadingBidderUsername,
            String leadingBidderEmail,
            String winningBidderId,
            String title
    ) {
        public BigDecimal minimumNextBid() {
            var increment = minBidIncrement != null ? minBidIncrement : BigDecimal.ONE;
            return currentPrice.add(increment);
        }
    }

    private static ResponseStatusException toResponseStatus(RestClientResponseException ex) {
        var message = ex.getResponseBodyAs(Map.class);
        if (message != null && message.get("message") instanceof String msg) {
            return new ResponseStatusException(HttpStatus.valueOf(ex.getStatusCode().value()), msg, ex);
        }
        if (message != null && message.get("detail") instanceof String detail) {
            return new ResponseStatusException(HttpStatus.valueOf(ex.getStatusCode().value()), detail, ex);
        }
        return new ResponseStatusException(HttpStatus.valueOf(ex.getStatusCode().value()), ex.getStatusText(), ex);
    }
}
