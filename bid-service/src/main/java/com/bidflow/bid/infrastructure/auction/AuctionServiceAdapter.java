package com.bidflow.bid.infrastructure.auction;

import com.bidflow.bid.application.port.out.AuctionPort;
import com.bidflow.bid.domain.model.Auction;
import com.bidflow.bid.infrastructure.config.CorrelationClientInterceptor;
import org.springframework.beans.factory.annotation.Value;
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
public class AuctionServiceAdapter implements AuctionPort {

    private final RestClient restClient;
    /**
     * Para as rotas que só um serviço pode chamar: vai com o token do bid-service, e não com o do usuário.
     */
    private final RestClient internalRestClient;

    public AuctionServiceAdapter(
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

    @Override
    public Auction getPublicAuction(UUID auctionId) {
        try {
            return restClient.get()
                    .uri("/auctions/public/{id}", auctionId)
                    .retrieve()
                    .body(AuctionResponse.class)
                    .toDomain();
        } catch (RestClientResponseException ex) {
            throw toResponseStatus(ex);
        } catch (Exception ex) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Unable to load auction", ex);
        }
    }

    @Override
    public Auction getAuction(UUID auctionId) {
        try {
            return internalRestClient.get()
                    .uri("/auctions/{id}/snapshot-system", auctionId)
                    .retrieve()
                    .body(AuctionResponse.class)
                    .toDomain();
        } catch (RestClientResponseException ex) {
            throw toResponseStatus(ex);
        } catch (Exception ex) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Unable to load auction snapshot", ex);
        }
    }

    @Override
    public void acceptBid(UUID auctionId, BigDecimal amount, String bidderId) {
        try {
            internalRestClient.post()
                    .uri("/auctions/{id}/accept-bid", auctionId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("amount", amount, "bidderId", bidderId))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException ex) {
            throw toResponseStatus(ex);
        } catch (Exception ex) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Unable to accept bid on auction", ex);
        }
    }

    /** Só os campos que usamos da resposta. O auction-service pode acrescentar outros sem nos afetar. */
    private record AuctionResponse(
            UUID id,
            String title,
            String status,
            BigDecimal currentPrice,
            BigDecimal minBidIncrement,
            String leadingBidderId,
            String leadingBidderUsername
    ) {
        Auction toDomain() {
            return new Auction(
                    id, title, status, currentPrice, minBidIncrement, leadingBidderId, leadingBidderUsername);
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
