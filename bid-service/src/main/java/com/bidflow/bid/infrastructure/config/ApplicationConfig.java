package com.bidflow.bid.infrastructure.config;

import com.bidflow.bid.application.port.in.PlaceBidUseCase;
import com.bidflow.bid.application.port.in.QueryBidsUseCase;
import com.bidflow.bid.application.port.in.RecoverPendingBidsUseCase;
import com.bidflow.bid.application.port.out.AuctionPort;
import com.bidflow.bid.application.port.out.BidEventPublisherPort;
import com.bidflow.bid.application.port.out.BidRateLimitPort;
import com.bidflow.bid.application.port.out.BidRepositoryPort;
import com.bidflow.bid.application.port.out.ProxyBidRepositoryPort;
import com.bidflow.bid.application.port.out.TransactionPort;
import com.bidflow.bid.application.service.BidSaga;
import com.bidflow.bid.application.service.PlaceBidService;
import com.bidflow.bid.application.service.ProxyBidResolver;
import com.bidflow.bid.application.service.QueryBidsService;
import com.bidflow.bid.application.service.RecoverPendingBidsService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** O único lugar que conhece os dois lados: monta os casos de uso com os adaptadores que o Spring encontrou. */
@Configuration
public class ApplicationConfig {

    @Bean
    BidSaga bidSaga(
            AuctionPort auctions,
            BidRepositoryPort bids,
            ProxyBidRepositoryPort proxyBids,
            BidEventPublisherPort events,
            TransactionPort transaction
    ) {
        return new BidSaga(auctions, bids, proxyBids, events, transaction);
    }

    @Bean
    ProxyBidResolver proxyBidResolver(
            AuctionPort auctions,
            BidRepositoryPort bids,
            ProxyBidRepositoryPort proxyBids,
            BidSaga saga
    ) {
        return new ProxyBidResolver(auctions, bids, proxyBids, saga);
    }

    @Bean
    PlaceBidUseCase placeBidUseCase(
            AuctionPort auctions,
            BidRepositoryPort bids,
            BidRateLimitPort rateLimit,
            BidSaga saga,
            ProxyBidResolver proxyBidResolver,
            TransactionPort transaction
    ) {
        return new PlaceBidService(auctions, bids, rateLimit, saga, proxyBidResolver, transaction);
    }

    @Bean
    RecoverPendingBidsUseCase recoverPendingBidsUseCase(
            BidRepositoryPort bids,
            BidSaga saga,
            ProxyBidResolver proxyBidResolver
    ) {
        return new RecoverPendingBidsService(bids, saga, proxyBidResolver);
    }

    @Bean
    QueryBidsUseCase queryBidsUseCase(
            AuctionPort auctions,
            BidRepositoryPort bids,
            ProxyBidRepositoryPort proxyBids
    ) {
        return new QueryBidsService(auctions, bids, proxyBids);
    }
}
