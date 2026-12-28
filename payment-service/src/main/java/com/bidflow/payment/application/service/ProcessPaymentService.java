package com.bidflow.payment.application.service;

import com.bidflow.payment.application.dto.PaymentView;
import com.bidflow.payment.application.dto.ProcessPaymentCommand;
import com.bidflow.payment.application.port.in.ProcessPaymentUseCase;
import com.bidflow.payment.application.port.out.PaymentEventPublisherPort;
import com.bidflow.payment.application.port.out.PaymentGatewayPort;
import com.bidflow.payment.application.port.out.PaymentGatewayPort.GatewayChargeResult;
import com.bidflow.payment.application.port.out.PaymentRepositoryPort;
import com.bidflow.payment.application.port.out.TransactionPort;
import com.bidflow.payment.domain.exception.PaymentAccessDeniedException;
import com.bidflow.payment.domain.exception.PaymentDeclinedException;
import com.bidflow.payment.domain.exception.PaymentNotFoundException;
import com.bidflow.payment.domain.model.Payment;
import com.bidflow.payment.domain.model.PaymentStatus;

import java.time.Instant;
import java.util.UUID;

public class ProcessPaymentService implements ProcessPaymentUseCase {

    private final PaymentRepositoryPort paymentRepository;
    private final PaymentGatewayPort paymentGateway;
    private final PaymentEventPublisherPort eventPublisher;
    private final TransactionPort transaction;

    public ProcessPaymentService(
            PaymentRepositoryPort paymentRepository,
            PaymentGatewayPort paymentGateway,
            PaymentEventPublisherPort eventPublisher,
            TransactionPort transaction
    ) {
        this.paymentRepository = paymentRepository;
        this.paymentGateway = paymentGateway;
        this.eventPublisher = eventPublisher;
        this.transaction = transaction;
    }

    /**
     * A cobrança fica entre duas transações: a primeira reserva o pagamento, a segunda grava o resultado e o evento.
     */
    @Override
    public PaymentView process(ProcessPaymentCommand command) {
        Payment reserved = transaction.inTransaction(() -> reserve(command));
        if (reserved.getStatus() == PaymentStatus.SUCCEEDED) {
            return PaymentView.from(reserved);
        }

        // Se o gateway não responder, a exceção sai daqui e o pagamento continua PROCESSING: não sabemos se cobrou.
        var chargeResult = paymentGateway.charge(reserved);

        Payment finished = transaction.inTransaction(() -> recordResult(reserved, chargeResult));
        // Só depois de gravar. Dentro da transação, a exceção desfaria a recusa e o evento.
        if (finished.getStatus() == PaymentStatus.FAILED) {
            throw new PaymentDeclinedException(chargeResult.failureReason());
        }
        return PaymentView.from(finished);
    }

    private Payment reserve(ProcessPaymentCommand command) {
        Payment payment = findForUpdate(command.paymentId());
        if (!command.admin() && !payment.isOwnedByBuyer(command.buyerId())) {
            throw new PaymentAccessDeniedException("Only the buyer can confirm this payment");
        }
        if (payment.getStatus() == PaymentStatus.SUCCEEDED) {
            return payment;
        }
        payment.beginProcessing(Instant.now());
        return paymentRepository.save(payment);
    }

    private Payment recordResult(Payment reserved, GatewayChargeResult chargeResult) {
        Payment payment = findForUpdate(reserved.getId());
        if (!payment.isAwaitingResultOf(reserved.chargeKey())) {
            return payment;
        }
        if (chargeResult.successful()) {
            payment.markSucceeded(chargeResult.reference(), Instant.now());
            payment = paymentRepository.save(payment);
            eventPublisher.publishCompleted(payment);
        } else {
            payment.markFailed(Instant.now());
            payment = paymentRepository.save(payment);
            eventPublisher.publishFailed(payment, chargeResult.failureReason());
        }
        return payment;
    }

    private Payment findForUpdate(UUID paymentId) {
        return paymentRepository.findByIdForUpdate(paymentId)
                .orElseThrow(() -> new PaymentNotFoundException(paymentId));
    }
}
