package com.bidflow.auction.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class AuctionExpiryScheduler {

    private static final Logger log = LoggerFactory.getLogger(AuctionExpiryScheduler.class);

    private final AuctionService auctionService;

    public AuctionExpiryScheduler(AuctionService auctionService) {
        this.auctionService = auctionService;
    }

    @Scheduled(fixedDelayString = "${bidflow.auction.expiry-check-ms:5000}")
    public void closeExpiredAuctions() {
        int closed = auctionService.endExpiredAuctions();
        if (closed > 0) {
            log.info("Scheduled close completed for {} auction(s)", closed);
        }
    }
}
