package com.bidflow.payment.infrastructure.messaging;

import com.bidflow.payment.application.port.out.PaymentEventPublisherPort;
import com.bidflow.payment.domain.model.Payment;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
public class KafkaPaymentEventPublisher implements PaymentEventPublisherPort {

    private final OutboxService outboxService;
    private final String topic;

    public KafkaPaymentEventPublisher(
            OutboxService outboxService,
            @Value("${bidflow.kafka.topics.payment-events}") String topic
    ) {
        this.outboxService = outboxService;
        this.topic = topic;
    }

    @Override
    public void publishCompleted(Payment payment) {
        outboxService.enqueue(topic, payment.getOrderId().toString(), toEvent(payment, "PAYMENT_COMPLETED", null));
    }

    @Override
    public void publishFailed(Payment payment, String reason) {
        outboxService.enqueue(topic, payment.getOrderId().toString(), toEvent(payment, "PAYMENT_FAILED", reason));
    }

    private static PaymentEvent toEvent(Payment payment, String eventType, String failureReason) {
        return new PaymentEvent(
                eventType,
                payment.getId(),
                payment.getOrderId(),
                payment.getAuctionId(),
                payment.getBuyerId(),
                payment.getSellerId(),
                payment.getAmount().amount(),
                payment.getGatewayReference(),
                failureReason,
                Instant.now()
        );
    }
}
