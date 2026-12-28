package com.bidflow.payment.infrastructure.persistence;

import com.bidflow.payment.application.port.out.PaymentRepositoryPort;
import com.bidflow.payment.domain.model.Payment;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
@Transactional
public class PaymentRepositoryAdapter implements PaymentRepositoryPort {

    private final PaymentJpaRepository jpaRepository;

    public PaymentRepositoryAdapter(PaymentJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public Payment save(Payment payment) {
        return PaymentPersistenceMapper.toDomain(
                jpaRepository.save(PaymentPersistenceMapper.toEntity(payment))
        );
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Payment> findById(UUID id) {
        return jpaRepository.findById(id).map(PaymentPersistenceMapper::toDomain);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<Payment> findByIdForUpdate(UUID id) {
        return jpaRepository.findByIdForUpdate(id).map(PaymentPersistenceMapper::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Payment> findByOrderId(UUID orderId) {
        return jpaRepository.findByOrderId(orderId).map(PaymentPersistenceMapper::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Payment> findByBuyerIdOrderByCreatedAtDesc(String buyerId) {
        return jpaRepository.findByBuyerIdOrderByCreatedAtDesc(buyerId).stream()
                .map(PaymentPersistenceMapper::toDomain)
                .toList();
    }
}
