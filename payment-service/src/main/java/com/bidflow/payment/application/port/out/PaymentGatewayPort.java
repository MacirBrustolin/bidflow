package com.bidflow.payment.application.port.out;

import com.bidflow.payment.domain.model.Money;
import com.bidflow.payment.domain.model.Payment;

public interface PaymentGatewayPort {

    GatewayChargeResult charge(Payment payment);

    record GatewayChargeResult(boolean successful, String reference, String failureReason) {

        public static GatewayChargeResult success(String reference) {
            return new GatewayChargeResult(true, reference, null);
        }

        public static GatewayChargeResult failure(String reason) {
            return new GatewayChargeResult(false, null, reason);
        }
    }
}
