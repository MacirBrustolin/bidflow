package com.bidflow.payment.infrastructure.config;

import com.bidflow.payment.application.dto.PaymentView;
import com.bidflow.payment.application.dto.ProcessPaymentCommand;
import com.bidflow.payment.application.port.in.ProcessPaymentUseCase;
import com.bidflow.payment.application.service.ProcessPaymentService;
import org.springframework.transaction.annotation.Transactional;

public class TransactionalProcessPaymentUseCase implements ProcessPaymentUseCase {

    private final ProcessPaymentService delegate;

    public TransactionalProcessPaymentUseCase(ProcessPaymentService delegate) {
        this.delegate = delegate;
    }

    @Override
    @Transactional
    public PaymentView process(ProcessPaymentCommand command) {
        return delegate.process(command);
    }
}
