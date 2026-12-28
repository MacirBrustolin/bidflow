package com.bidflow.payment.infrastructure.gateway;

import com.bidflow.payment.application.port.out.PaymentGatewayPort;
import com.bidflow.payment.domain.model.Payment;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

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
        // Um gateway real recebe a chave (na Stripe, o cabeçalho Idempotency-Key). Aqui ela vira a própria referência.
        return GatewayChargeResult.success("stub-" + payment.chargeKey());
    }

    private static boolean endsWithDeclineAmount(BigDecimal amount) {
        var cents = amount.remainder(BigDecimal.ONE).movePointRight(2).intValue();
        return cents == 99;
    }
}
