package com.bidflow.bid.application.port.out;

import com.bidflow.bid.domain.model.Bid;

public interface BidEventPublisherPort {

    /** Avisa que um lance foi aceito, com o título do leilão e quem acabou de ser superado. */
    void publishPlaced(Bid bid, AuctionAnswer.Accepted answer);
}
