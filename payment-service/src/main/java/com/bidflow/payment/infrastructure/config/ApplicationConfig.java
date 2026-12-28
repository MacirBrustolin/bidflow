package com.bidflow.payment.infrastructure.config;

import com.bidflow.payment.application.port.in.CreatePaymentFromOrderUseCase;
import com.bidflow.payment.application.port.in.ProcessPaymentUseCase;
import com.bidflow.payment.application.port.in.QueryPaymentUseCase;
import com.bidflow.payment.application.port.out.PaymentEventPublisherPort;
import com.bidflow.payment.application.port.out.PaymentGatewayPort;
import com.bidflow.payment.application.port.out.PaymentRepositoryPort;
import com.bidflow.payment.application.port.out.TransactionPort;
import com.bidflow.payment.application.service.CreatePaymentFromOrderService;
import com.bidflow.payment.application.service.ProcessPaymentService;
import com.bidflow.payment.application.service.QueryPaymentService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ApplicationConfig {

    @Bean
    CreatePaymentFromOrderUseCase createPaymentFromOrderUseCase(PaymentRepositoryPort paymentRepository) {
        return new CreatePaymentFromOrderService(paymentRepository);
    }

    @Bean
    ProcessPaymentUseCase processPaymentUseCase(
            PaymentRepositoryPort paymentRepository,
            PaymentGatewayPort paymentGateway,
            PaymentEventPublisherPort eventPublisher,
            TransactionPort transaction
    ) {
        return new ProcessPaymentService(paymentRepository, paymentGateway, eventPublisher, transaction);
    }

    @Bean
    QueryPaymentUseCase queryPaymentUseCase(PaymentRepositoryPort paymentRepository) {
        return new QueryPaymentService(paymentRepository);
    }
}
