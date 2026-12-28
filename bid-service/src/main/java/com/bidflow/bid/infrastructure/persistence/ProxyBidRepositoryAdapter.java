package com.bidflow.bid.infrastructure.persistence;

import com.bidflow.bid.application.port.out.ProxyBidRepositoryPort;
import com.bidflow.bid.domain.model.ProxyBid;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
public class ProxyBidRepositoryAdapter implements ProxyBidRepositoryPort {

    private final ProxyBidJpaRepository proxyBids;

    public ProxyBidRepositoryAdapter(ProxyBidJpaRepository proxyBids) {
        this.proxyBids = proxyBids;
    }

    @Override
    public void save(ProxyBid proxyBid) {
        proxyBids.save(ProxyBidJpaEntity.from(proxyBid));
    }

    @Override
    public Optional<ProxyBid> find(UUID auctionId, String bidderId) {
        return proxyBids.findById(new ProxyBidId(auctionId, bidderId)).map(ProxyBidJpaEntity::toDomain);
    }

    @Override
    public List<ProxyBid> findByAuctionHighestFirst(UUID auctionId) {
        return proxyBids.findByAuctionIdOrderByMaxAmountDesc(auctionId).stream()
                .map(ProxyBidJpaEntity::toDomain)
                .toList();
    }
}
