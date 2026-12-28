package com.bidflow.payment.application.port.out;

import com.bidflow.payment.domain.model.Payment;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaymentRepositoryPort {

    Payment save(Payment payment);

    Optional<Payment> findById(UUID id);

    /**
     * Ninguém mais altera o pagamento até o fim da transação atual.
     */
    Optional<Payment> findByIdForUpdate(UUID id);

    Optional<Payment> findByOrderId(UUID orderId);

    List<Payment> findByBuyerIdOrderByCreatedAtDesc(String buyerId);
}
