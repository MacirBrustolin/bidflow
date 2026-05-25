package com.bidflow.auction.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class AuctionEndingSoonScheduler {

    private static final Logger log = LoggerFactory.getLogger(AuctionEndingSoonScheduler.class);

    private final AuctionService auctionService;

    public AuctionEndingSoonScheduler(AuctionService auctionService) {
        this.auctionService = auctionService;
    }

    @Scheduled(fixedDelayString = "${bidflow.auction.ending-soon.poll-ms:60000}")
    public void poll() {
        int count = auctionService.notifyEndingSoon();
        if (count > 0) {
            log.info("Published {} ending-soon notifications", count);
        }
    }
}
