package com.bidflow.payment.infrastructure.web;

import com.bidflow.payment.application.dto.ProcessPaymentCommand;
import com.bidflow.payment.application.port.in.ProcessPaymentUseCase;
import com.bidflow.payment.application.port.in.QueryPaymentUseCase;
import com.bidflow.payment.infrastructure.web.dto.PaymentResponse;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/payments")
public class PaymentController {

    private final QueryPaymentUseCase queryPayment;
    private final ProcessPaymentUseCase processPayment;

    public PaymentController(QueryPaymentUseCase queryPayment, ProcessPaymentUseCase processPayment) {
        this.queryPayment = queryPayment;
        this.processPayment = processPayment;
    }

    @GetMapping
    public List<PaymentResponse> list(@AuthenticationPrincipal Jwt jwt) {
        return queryPayment.listForBuyer(jwt.getSubject()).stream()
                .map(PaymentResponse::from)
                .toList();
    }

    @GetMapping("/{id}")
    public PaymentResponse get(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        return PaymentResponse.from(queryPayment.getById(id, jwt.getSubject(), isAdmin(jwt)));
    }

    @GetMapping("/by-order/{orderId}")
    public PaymentResponse getByOrder(@PathVariable UUID orderId, @AuthenticationPrincipal Jwt jwt) {
        return PaymentResponse.from(queryPayment.getByOrderId(orderId, jwt.getSubject(), isAdmin(jwt)));
    }

    @PostMapping("/{id}/confirm")
    public PaymentResponse confirm(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        return PaymentResponse.from(processPayment.process(
                new ProcessPaymentCommand(id, jwt.getSubject(), isAdmin(jwt))
        ));
    }

    @PostMapping("/by-order/{orderId}/confirm")
    public PaymentResponse confirmByOrder(@PathVariable UUID orderId, @AuthenticationPrincipal Jwt jwt) {
        var payment = queryPayment.getByOrderId(orderId, jwt.getSubject(), isAdmin(jwt));
        return PaymentResponse.from(processPayment.process(
                new ProcessPaymentCommand(payment.id(), jwt.getSubject(), isAdmin(jwt))
        ));
    }

    private static boolean isAdmin(Jwt jwt) {
        var realmAccess = jwt.getClaimAsMap("realm_access");
        if (realmAccess == null || !(realmAccess.get("roles") instanceof List<?> roles)) {
            return false;
        }
        return roles.stream().anyMatch("ADMIN"::equals);
    }
}
