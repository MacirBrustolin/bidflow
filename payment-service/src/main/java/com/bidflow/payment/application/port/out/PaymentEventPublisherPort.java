package com.bidflow.payment.application.port.out;

import com.bidflow.payment.domain.model.Payment;

public interface PaymentEventPublisherPort {

    void publishCompleted(Payment payment);

    void publishFailed(Payment payment, String reason);
}
