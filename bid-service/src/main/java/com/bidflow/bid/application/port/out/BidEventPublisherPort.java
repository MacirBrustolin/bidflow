package com.bidflow.bid.application.port.out;

import com.bidflow.bid.domain.model.Auction;
import com.bidflow.bid.domain.model.Bid;

public interface BidEventPublisherPort {

    /** @param before o leilão antes deste lance, com o líder que acabou de ser superado */
    void publishPlaced(Bid bid, Auction before);
}
