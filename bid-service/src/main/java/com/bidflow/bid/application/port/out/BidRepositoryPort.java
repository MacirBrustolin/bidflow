package com.bidflow.bid.application.port.out;

import com.bidflow.bid.application.dto.BidPage;
import com.bidflow.bid.domain.model.Bid;

import java.util.Optional;
import java.util.UUID;

public interface BidRepositoryPort {

    void save(Bid bid);

    Optional<Bid> findById(UUID bidId);

    Optional<Bid> findLeader(UUID auctionId);

    /** Do mais novo para o mais antigo. */
    BidPage findByAuction(UUID auctionId, int page, int size);

    void saveIdempotencyKey(String bidderId, String idempotencyKey, UUID bidId);

    Optional<Bid> findByIdempotencyKey(String bidderId, String idempotencyKey);
}
