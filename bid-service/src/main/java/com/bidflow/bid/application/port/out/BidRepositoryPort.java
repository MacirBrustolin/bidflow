package com.bidflow.bid.application.port.out;

import com.bidflow.bid.application.dto.BidPage;
import com.bidflow.bid.domain.model.Bid;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BidRepositoryPort {

    void save(Bid bid);

    /**
     * Grava o resultado de um lance pendente.
     *
     * @return false se ele já estava terminado, por outra réplica ou pela tarefa de recuperação
     */
    boolean finish(Bid bid);

    /** Do mais antigo para o mais novo. */
    List<Bid> findPendingPlacedBefore(Instant limit);

    Optional<Bid> findById(UUID bidId);

    /** Só entre os lances aceitos. */
    Optional<Bid> findLeader(UUID auctionId);

    /** Só os aceitos, do mais novo para o mais antigo. */
    BidPage findByAuction(UUID auctionId, int page, int size);

    void saveIdempotencyKey(String bidderId, String idempotencyKey, UUID bidId);

    Optional<Bid> findByIdempotencyKey(String bidderId, String idempotencyKey);

    /** Depois de uma recusa, a pessoa pode usar a mesma chave para tentar outro valor. */
    void releaseIdempotencyKey(UUID bidId);
}
