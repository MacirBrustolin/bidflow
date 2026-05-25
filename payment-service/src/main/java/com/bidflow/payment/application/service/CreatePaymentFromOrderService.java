package com.bidflow.payment.application.service;

import com.bidflow.payment.application.dto.CreatePaymentCommand;
import com.bidflow.payment.application.dto.PaymentView;
import com.bidflow.payment.application.port.in.CreatePaymentFromOrderUseCase;
import com.bidflow.payment.application.port.out.PaymentRepositoryPort;
import com.bidflow.payment.domain.model.Money;
import com.bidflow.payment.domain.model.Payment;

import java.time.Instant;
import java.util.UUID;

public class CreatePaymentFromOrderService implements CreatePaymentFromOrderUseCase {

    private final PaymentRepositoryPort paymentRepository;

    public CreatePaymentFromOrderService(PaymentRepositoryPort paymentRepository) {
        this.paymentRepository = paymentRepository;
    }

    @Override
    public PaymentView create(CreatePaymentCommand command) {
        return paymentRepository.findByOrderId(command.orderId())
                .map(PaymentView::from)
                .orElseGet(() -> {
                    var payment = Payment.createForOrder(
                            UUID.randomUUID(),
                            command.orderId(),
                            command.auctionId(),
                            command.buyerId(),
                            command.sellerId(),
                            Money.of(command.amount()),
                            Instant.now()
                    );
                    return PaymentView.from(paymentRepository.save(payment));
                });
    }
}
