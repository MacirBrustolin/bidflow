package com.bidflow.payment.application.service;

import com.bidflow.payment.application.dto.CreatePaymentCommand;
import com.bidflow.payment.application.port.out.PaymentRepositoryPort;
import com.bidflow.payment.domain.model.Money;
import com.bidflow.payment.domain.model.Payment;
import com.bidflow.payment.domain.model.PaymentStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CreatePaymentFromOrderServiceTest {

    @Mock
    PaymentRepositoryPort paymentRepository;

    @Test
    void createsPaymentWhenNoneExists() {
        var service = new CreatePaymentFromOrderService(paymentRepository);
        var orderId = UUID.randomUUID();
        when(paymentRepository.findByOrderId(orderId)).thenReturn(Optional.empty());
        when(paymentRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        var view = service.create(new CreatePaymentCommand(
                orderId,
                UUID.randomUUID(),
                "buyer",
                "seller",
                new BigDecimal("99.00")
        ));

        assertThat(view.orderId()).isEqualTo(orderId);
        assertThat(view.status()).isEqualTo(PaymentStatus.INITIATED);
        verify(paymentRepository).save(any());
    }

    @Test
    void isIdempotentForSameOrder() {
        var service = new CreatePaymentFromOrderService(paymentRepository);
        var orderId = UUID.randomUUID();
        var existing = Payment.createForOrder(
                UUID.randomUUID(),
                orderId,
                UUID.randomUUID(),
                "buyer",
                "seller",
                Money.of(new BigDecimal("99.00")),
                Instant.now()
        );
        when(paymentRepository.findByOrderId(orderId)).thenReturn(Optional.of(existing));

        var view = service.create(new CreatePaymentCommand(
                orderId,
                UUID.randomUUID(),
                "buyer",
                "seller",
                new BigDecimal("99.00")
        ));

        assertThat(view.id()).isEqualTo(existing.getId());
        verify(paymentRepository, never()).save(any());
    }
}
