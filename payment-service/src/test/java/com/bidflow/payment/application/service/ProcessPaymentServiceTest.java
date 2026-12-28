package com.bidflow.payment.application.service;

import com.bidflow.payment.application.dto.ProcessPaymentCommand;
import com.bidflow.payment.application.port.out.PaymentEventPublisherPort;
import com.bidflow.payment.application.port.out.PaymentGatewayPort;
import com.bidflow.payment.application.port.out.PaymentRepositoryPort;
import com.bidflow.payment.application.port.out.TransactionPort;
import com.bidflow.payment.domain.exception.PaymentAccessDeniedException;
import com.bidflow.payment.domain.exception.PaymentDeclinedException;
import com.bidflow.payment.domain.exception.PaymentNotFoundException;
import com.bidflow.payment.domain.model.Money;
import com.bidflow.payment.domain.model.Payment;
import com.bidflow.payment.domain.model.PaymentStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProcessPaymentServiceTest {

    @Mock
    PaymentRepositoryPort paymentRepository;
    @Mock
    PaymentGatewayPort paymentGateway;
    @Mock
    PaymentEventPublisherPort eventPublisher;

    ProcessPaymentService service;

    UUID paymentId = UUID.randomUUID();
    UUID orderId = UUID.randomUUID();
    Payment payment;

    @BeforeEach
    void setUp() {
        service = new ProcessPaymentService(paymentRepository, paymentGateway, eventPublisher, new TransactionPort() {
            @Override
            public <T> T inTransaction(Supplier<T> work) {
                return work.get();
            }
        });
        payment = Payment.createForOrder(
                paymentId,
                orderId,
                UUID.randomUUID(),
                "buyer-1",
                "seller-1",
                Money.of(new BigDecimal("150.00")),
                Instant.parse("2026-01-01T00:00:00Z")
        );
    }

    @Test
    void processesPaymentForBuyer() {
        when(paymentRepository.findByIdForUpdate(paymentId)).thenReturn(Optional.of(payment));
        when(paymentGateway.charge(any())).thenReturn(PaymentGatewayPort.GatewayChargeResult.success("ref-1"));
        when(paymentRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        var result = service.process(new ProcessPaymentCommand(paymentId, "buyer-1", false));

        assertThat(result.status()).isEqualTo(PaymentStatus.SUCCEEDED);
        verify(eventPublisher).publishCompleted(any());
    }

    @Test
    void rejectsNonBuyer() {
        when(paymentRepository.findByIdForUpdate(paymentId)).thenReturn(Optional.of(payment));

        assertThatThrownBy(() -> service.process(new ProcessPaymentCommand(paymentId, "other", false)))
                .isInstanceOf(PaymentAccessDeniedException.class);
        verify(paymentGateway, never()).charge(any());
    }

    @Test
    void returnsExistingWhenAlreadySucceeded() {
        payment.beginProcessing(Instant.now());
        payment.markSucceeded("ref", Instant.now());
        when(paymentRepository.findByIdForUpdate(paymentId)).thenReturn(Optional.of(payment));

        var result = service.process(new ProcessPaymentCommand(paymentId, "buyer-1", false));

        assertThat(result.status()).isEqualTo(PaymentStatus.SUCCEEDED);
        verify(paymentGateway, never()).charge(any());
    }

    @Test
    void publishesFailureWhenGatewayDeclines() {
        when(paymentRepository.findByIdForUpdate(paymentId)).thenReturn(Optional.of(payment));
        when(paymentGateway.charge(any())).thenReturn(PaymentGatewayPort.GatewayChargeResult.failure("declined"));
        when(paymentRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        assertThatThrownBy(() -> service.process(new ProcessPaymentCommand(paymentId, "buyer-1", false)))
                .isInstanceOf(PaymentDeclinedException.class)
                .hasMessageContaining("declined");

        verify(eventPublisher).publishFailed(any(), org.mockito.ArgumentMatchers.eq("declined"));
    }

    @Test
    void throwsWhenPaymentMissing() {
        when(paymentRepository.findByIdForUpdate(paymentId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.process(new ProcessPaymentCommand(paymentId, "buyer-1", false)))
                .isInstanceOf(PaymentNotFoundException.class);
    }
}
