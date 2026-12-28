package com.bidflow.bid.infrastructure.config;

import com.bidflow.bid.application.port.in.PlaceBidUseCase;
import com.bidflow.bid.application.port.in.QueryBidsUseCase;
import com.bidflow.bid.application.port.out.AuctionPort;
import com.bidflow.bid.application.port.out.BidEventPublisherPort;
import com.bidflow.bid.application.port.out.BidRateLimitPort;
import com.bidflow.bid.application.port.out.BidRepositoryPort;
import com.bidflow.bid.application.port.out.ProxyBidRepositoryPort;
import com.bidflow.bid.application.port.out.TransactionPort;
import com.bidflow.bid.application.service.BidRecorder;
import com.bidflow.bid.application.service.PlaceBidService;
import com.bidflow.bid.application.service.ProxyBidResolver;
import com.bidflow.bid.application.service.QueryBidsService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** O único lugar que conhece os dois lados: monta os casos de uso com os adaptadores que o Spring encontrou. */
@Configuration
public class ApplicationConfig {

    @Bean
    PlaceBidUseCase placeBidUseCase(
            AuctionPort auctions,
            BidRepositoryPort bids,
            ProxyBidRepositoryPort proxyBids,
            BidRateLimitPort rateLimit,
            BidEventPublisherPort events,
            TransactionPort transaction
    ) {
        var recorder = new BidRecorder(auctions, bids, events);
        var proxyBidResolver = new ProxyBidResolver(auctions, proxyBids, recorder);
        return new PlaceBidService(auctions, bids, proxyBids, rateLimit, recorder, proxyBidResolver, transaction);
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
