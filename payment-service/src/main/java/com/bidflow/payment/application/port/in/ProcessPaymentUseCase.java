package com.bidflow.payment.application.port.in;

import com.bidflow.payment.application.dto.PaymentView;
import com.bidflow.payment.application.dto.ProcessPaymentCommand;

public interface ProcessPaymentUseCase {

    PaymentView process(ProcessPaymentCommand command);
}
