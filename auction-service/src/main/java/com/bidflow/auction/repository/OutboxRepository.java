package com.bidflow.auction.repository;

import com.bidflow.auction.domain.entity.OutboxMessage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

public interface OutboxRepository extends JpaRepository<OutboxMessage, UUID> {

    List<OutboxMessage> findTop50ByPublishedAtIsNullOrderByPositionAsc();

    /**
     * Tenta obter uma trava do Postgres, sem esperar. Ela vale para o banco inteiro, então só uma réplica do
     * serviço a consegue por vez, e é liberada sozinha no fim da transação, mesmo se o pod cair.
     */
    @Query(value = "SELECT pg_try_advisory_xact_lock(:lockId)", nativeQuery = true)
    boolean tryLock(long lockId);

    long countByPublishedAtIsNull();
}
