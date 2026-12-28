package com.bidflow.bid.application.port.in;

import com.bidflow.bid.application.dto.BidPage;
import com.bidflow.bid.domain.model.Bid;
import com.bidflow.bid.domain.model.ProxyBid;

import java.util.Optional;
import java.util.UUID;

public interface QueryBidsUseCase {

    Bid getById(UUID bidId);

    Bid getLeader(UUID auctionId);

    BidPage listByAuction(UUID auctionId, int page, int size);

    /** Para quem não fez login: só mostra os lances de um leilão encerrado. */
    BidPage listByEndedAuction(UUID auctionId, int page, int size);

    Optional<ProxyBid> findProxyBid(UUID auctionId, String bidderId);
}
