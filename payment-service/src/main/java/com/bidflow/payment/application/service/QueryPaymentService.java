package com.bidflow.payment.application.service;

import com.bidflow.payment.application.dto.PaymentView;
import com.bidflow.payment.application.port.in.QueryPaymentUseCase;
import com.bidflow.payment.application.port.out.PaymentRepositoryPort;
import com.bidflow.payment.domain.exception.PaymentAccessDeniedException;
import com.bidflow.payment.domain.exception.PaymentNotFoundException;
import com.bidflow.payment.domain.model.Payment;

import java.util.List;
import java.util.UUID;

public class QueryPaymentService implements QueryPaymentUseCase {

    private final PaymentRepositoryPort paymentRepository;

    public QueryPaymentService(PaymentRepositoryPort paymentRepository) {
        this.paymentRepository = paymentRepository;
    }

    @Override
    public PaymentView getById(UUID paymentId, String userId, boolean admin) {
        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new PaymentNotFoundException(paymentId));
        assertCanView(payment, userId, admin);
        return PaymentView.from(payment);
    }

    @Override
    public PaymentView getByOrderId(UUID orderId, String userId, boolean admin) {
        Payment payment = paymentRepository.findByOrderId(orderId)
                .orElseThrow(() -> new PaymentNotFoundException(orderId));
        assertCanView(payment, userId, admin);
        return PaymentView.from(payment);
    }

    @Override
    public List<PaymentView> listForBuyer(String buyerId) {
        return paymentRepository.findByBuyerIdOrderByCreatedAtDesc(buyerId).stream()
                .map(PaymentView::from)
                .toList();
    }

    private static void assertCanView(Payment payment, String userId, boolean admin) {
        if (admin) {
            return;
        }
        if (!payment.isOwnedByBuyer(userId) && !payment.getSellerId().equals(userId)) {
            throw new PaymentAccessDeniedException("You cannot view this payment");
        }
    }
}
