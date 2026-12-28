package com.bidflow.bid.infrastructure.auction;

import com.bidflow.bid.application.port.out.AuctionAnswer;
import com.bidflow.bid.application.port.out.AuctionPort;
import com.bidflow.bid.domain.exception.AuctionNotFoundException;
import com.bidflow.bid.domain.exception.AuctionUnavailableException;
import com.bidflow.bid.domain.exception.BidHistoryNotPublicException;
import com.bidflow.bid.domain.model.Auction;
import com.bidflow.bid.domain.model.Bid;
import com.bidflow.bid.infrastructure.config.CorrelationClientInterceptor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.ClientHttpRequestFactorySettings;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.client.web.client.OAuth2ClientHttpRequestInterceptor;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.math.BigDecimal;
import java.time.Duration;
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
            @Value("${bidflow.auction-service.connect-timeout:1s}") Duration connectTimeout,
            @Value("${bidflow.auction-service.read-timeout:2s}") Duration readTimeout,
            OAuth2ClientHttpRequestInterceptor serviceTokenInterceptor
    ) {
        // O gateway desiste em 5 s. Precisamos desistir antes, para responder que o lance ficou pendente.
        var timeouts = ClientHttpRequestFactorySettings.defaults()
                .withConnectTimeout(connectTimeout)
                .withReadTimeout(readTimeout);
        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(ClientHttpRequestFactoryBuilder.detect().build(timeouts))
                .requestInterceptor(new CorrelationClientInterceptor())
                .build();
        this.internalRestClient = restClient.mutate()
                .requestInterceptor(serviceTokenInterceptor)
                .build();
    }

    @Override
    public Auction getPublicAuction(UUID auctionId) {
        try {
            return load(restClient, "/auctions/public/{id}", auctionId);
        } catch (AuctionUnavailableException ex) {
            if (ex.getCause() instanceof HttpClientErrorException.Forbidden forbidden) {
                throw new BidHistoryNotPublicException(messageOf(forbidden));
            }
            throw ex;
        }
    }

    @Override
    public Auction getAuction(UUID auctionId) {
        return load(internalRestClient, "/auctions/{id}/snapshot-system", auctionId);
    }

    private static Auction load(RestClient client, String uri, UUID auctionId) {
        try {
            return client.get().uri(uri, auctionId).retrieve().body(AuctionResponse.class).toDomain();
        } catch (HttpClientErrorException.NotFound ex) {
            throw new AuctionNotFoundException(messageOf(ex));
        } catch (Exception ex) {
            throw new AuctionUnavailableException("Unable to load auction", ex);
        }
    }

    /**
     * Só é recusa o que o leilão respondeu sobre este lance. Um 5xx, um tempo esgotado ou um token recusado não dizem se
     * uma tentativa anterior já foi aceita, então o lance continua pendente.
     */
    @Override
    public AuctionAnswer acceptBid(Bid bid) {
        try {
            var response = internalRestClient.post()
                    .uri("/auctions/{id}/accept-bid", bid.auctionId())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("bidId", bid.id(), "amount", bid.amount(), "bidderId", bid.bidderId()))
                    .retrieve()
                    .body(AcceptedBidResponse.class);
            return new AuctionAnswer.Accepted(response.title(), response.previousLeaderId());
        } catch (HttpClientErrorException.Conflict | HttpClientErrorException.NotFound
                 | HttpClientErrorException.BadRequest ex) {
            return new AuctionAnswer.Refused(messageOf(ex));
        } catch (Exception ex) {
            throw new AuctionUnavailableException("No answer from auction-service: " + ex.getMessage(), ex);
        }
    }

    /** Só os campos que usamos da resposta. O auction-service pode acrescentar outros sem nos afetar. */
    private record AuctionResponse(
            UUID id,
            String sellerId,
            String title,
            String status,
            BigDecimal currentPrice,
            BigDecimal minBidIncrement,
            String leadingBidderId,
            String leadingBidderUsername
    ) {
        Auction toDomain() {
            return new Auction(id, sellerId, title, status, currentPrice, minBidIncrement, leadingBidderId,
                    leadingBidderUsername);
        }
    }

    private record AcceptedBidResponse(String title, String previousLeaderId) {
    }

    private static String messageOf(HttpClientErrorException ex) {
        try {
            var body = ex.getResponseBodyAs(Map.class);
            if (body != null && body.get("message") instanceof String message) {
                return message;
            }
        } catch (RestClientException notJson) {
            // Sem um corpo que saibamos ler, fica o nome do status
        }
        return ex.getStatusText();
    }
}
