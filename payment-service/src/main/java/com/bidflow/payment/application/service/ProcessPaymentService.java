package com.bidflow.payment.application.service;

import com.bidflow.payment.application.dto.PaymentView;
import com.bidflow.payment.application.dto.ProcessPaymentCommand;
import com.bidflow.payment.application.port.in.ProcessPaymentUseCase;
import com.bidflow.payment.application.port.out.PaymentEventPublisherPort;
import com.bidflow.payment.application.port.out.PaymentGatewayPort;
import com.bidflow.payment.application.port.out.PaymentRepositoryPort;
import com.bidflow.payment.domain.exception.PaymentAccessDeniedException;
import com.bidflow.payment.domain.exception.PaymentNotFoundException;
import com.bidflow.payment.domain.model.Payment;

import java.time.Instant;

public class ProcessPaymentService implements ProcessPaymentUseCase {

    private final PaymentRepositoryPort paymentRepository;
    private final PaymentGatewayPort paymentGateway;
    private final PaymentEventPublisherPort eventPublisher;

    public ProcessPaymentService(
            PaymentRepositoryPort paymentRepository,
            PaymentGatewayPort paymentGateway,
            PaymentEventPublisherPort eventPublisher
    ) {
        this.paymentRepository = paymentRepository;
        this.paymentGateway = paymentGateway;
        this.eventPublisher = eventPublisher;
    }

    @Override
    public PaymentView process(ProcessPaymentCommand command) {
        Payment payment = paymentRepository.findById(command.paymentId())
                .orElseThrow(() -> new PaymentNotFoundException(command.paymentId()));

        if (!command.admin() && !payment.isOwnedByBuyer(command.buyerId())) {
            throw new PaymentAccessDeniedException("Only the buyer can confirm this payment");
        }

        if (payment.getStatus() == com.bidflow.payment.domain.model.PaymentStatus.SUCCEEDED) {
            return PaymentView.from(payment);
        }

        payment.beginProcessing();
        paymentRepository.save(payment);

        var chargeResult = paymentGateway.charge(payment);
        var now = Instant.now();

        if (chargeResult.successful()) {
            payment.markSucceeded(chargeResult.reference(), now);
            payment = paymentRepository.save(payment);
            eventPublisher.publishCompleted(payment);
            return PaymentView.from(payment);
        }

        payment.markFailed(now);
        payment = paymentRepository.save(payment);
        eventPublisher.publishFailed(payment, chargeResult.failureReason());
        throw new IllegalStateException(chargeResult.failureReason() != null
                ? chargeResult.failureReason()
                : "Payment was declined");
    }
}
