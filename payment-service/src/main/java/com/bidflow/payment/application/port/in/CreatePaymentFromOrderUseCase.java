package com.bidflow.payment.application.port.in;

import com.bidflow.payment.application.dto.CreatePaymentCommand;
import com.bidflow.payment.application.dto.PaymentView;

public interface CreatePaymentFromOrderUseCase {

    PaymentView create(CreatePaymentCommand command);
}
