package com.bidflow.bid.application.service;

import com.bidflow.bid.application.port.in.RecoverPendingBidsUseCase;
import com.bidflow.bid.application.port.out.BidRepositoryPort;
import com.bidflow.bid.domain.model.BidStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.time.Instant;

public class RecoverPendingBidsService implements RecoverPendingBidsUseCase {

    private static final Logger log = LoggerFactory.getLogger(RecoverPendingBidsService.class);

    /** Antes disso, a requisição que criou o lance provavelmente ainda está cuidando dele. */
    static final Duration GRACE_PERIOD = Duration.ofSeconds(10);

    private final BidRepositoryPort bids;
    private final BidSaga saga;
    private final ProxyBidResolver proxyBidResolver;

    public RecoverPendingBidsService(BidRepositoryPort bids, BidSaga saga, ProxyBidResolver proxyBidResolver) {
        this.bids = bids;
        this.saga = saga;
        this.proxyBidResolver = proxyBidResolver;
    }

    @Override
    public void recover() {
        for (var pending : bids.findPendingPlacedBefore(Instant.now().minus(GRACE_PERIOD))) {
            try {
                var bid = saga.proceed(pending);
                log.info("Recovered bid {}: {}", bid.id(), bid.status());
                if (bid.status() == BidStatus.ACCEPTED) {
                    proxyBidResolver.resolve(bid.auctionId());
                }
            } catch (Exception ex) {
                // Continua PENDING, e a próxima execução tenta de novo. Um lance com erro não segura os outros.
                log.error("Failed to recover bid {}", pending.id(), ex);
            }
        }
    }
}
