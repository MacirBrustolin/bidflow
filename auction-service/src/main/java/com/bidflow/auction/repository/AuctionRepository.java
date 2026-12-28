package com.bidflow.auction.repository;

import com.bidflow.auction.domain.entity.Auction;
import com.bidflow.auction.domain.enums.AuctionStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AuctionRepository extends JpaRepository<Auction, UUID>, JpaSpecificationExecutor<Auction> {

    List<Auction> findByStatus(AuctionStatus status);

    Page<Auction> findByStatus(AuctionStatus status, Pageable pageable);

    List<Auction> findBySellerId(String sellerId);

    Page<Auction> findBySellerId(String sellerId, Pageable pageable);

    /**
     * Lê e tranca a linha (SELECT ... FOR UPDATE) até o fim da transação. Quem chegar depois espera, e então lê o
     * valor já atualizado. Use antes de qualquer outra leitura do mesmo leilão na transação: se ele já estiver em
     * memória, o Hibernate devolve a cópia antiga.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM Auction a WHERE a.id = :id")
    Optional<Auction> findByIdForUpdate(@Param("id") UUID id);

    /**
     * Só os ids, porque o estado de cada leilão será lido de novo, com a linha trancada.
     */
    @Query("SELECT a.id FROM Auction a WHERE a.status = :status AND a.endsAt < :limit ORDER BY a.endsAt")
    List<UUID> findIdsByStatusAndEndsAtBefore(@Param("status") AuctionStatus status, @Param("limit") Instant limit);

    @Query("""
            SELECT a.id FROM Auction a
            WHERE a.status = :status AND a.endsAt > :from AND a.endsAt < :until AND a.endingSoonNotified = false
            """)
    List<UUID> findIdsToNotifyEndingSoon(
            @Param("status") AuctionStatus status,
            @Param("from") Instant from,
            @Param("until") Instant until
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE Auction a
            SET a.currentPrice = :amount,
                a.leadingBidderId = :bidderId
            WHERE a.id = :auctionId
              AND a.status = :status
              AND a.currentPrice < :amount
            """)
    int updatePriceIfHigher(
            @Param("auctionId") UUID auctionId,
            @Param("amount") BigDecimal amount,
            @Param("bidderId") String bidderId,
            @Param("status") AuctionStatus status
    );
}
