package com.bidflow.payment.infrastructure.gateway;

import com.bidflow.payment.application.port.out.PaymentGatewayPort;
import com.bidflow.payment.domain.model.Payment;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.UUID;

@Component
public class StubPaymentGatewayAdapter implements PaymentGatewayPort {

    private final boolean simulateFailures;

    public StubPaymentGatewayAdapter(
            @Value("${bidflow.payment.stub.simulate-failures:false}") boolean simulateFailures
    ) {
        this.simulateFailures = simulateFailures;
    }

    @Override
    public GatewayChargeResult charge(Payment payment) {
        if (simulateFailures && endsWithDeclineAmount(payment.getAmount().amount())) {
            return GatewayChargeResult.failure("Card declined (stub gateway)");
        }
        return GatewayChargeResult.success("stub-" + UUID.randomUUID());
    }

    private static boolean endsWithDeclineAmount(BigDecimal amount) {
        var cents = amount.remainder(BigDecimal.ONE).movePointRight(2).intValue();
        return cents == 99;
    }
}
