package com.bidflow.bid.application.port.out;

import com.bidflow.bid.domain.model.ProxyBid;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProxyBidRepositoryPort {

    /** Grava, ou troca o valor máximo que a pessoa já tinha neste leilão. */
    void save(ProxyBid proxyBid);

    Optional<ProxyBid> find(UUID auctionId, String bidderId);

    List<ProxyBid> findByAuctionHighestFirst(UUID auctionId);
}
