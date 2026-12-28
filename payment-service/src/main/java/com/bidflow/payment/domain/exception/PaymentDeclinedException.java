package com.bidflow.payment.domain.exception;

public class PaymentDeclinedException extends RuntimeException {

    public PaymentDeclinedException(String reason) {
        super(reason != null ? reason : "Payment was declined");
    }
}
