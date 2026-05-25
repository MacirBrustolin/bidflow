package com.bidflow.payment.infrastructure.messaging;

import com.bidflow.payment.application.port.out.PaymentEventPublisherPort;
import com.bidflow.payment.domain.model.Payment;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
public class KafkaPaymentEventPublisher implements PaymentEventPublisherPort {

    private final KafkaTemplate<String, PaymentEvent> kafkaTemplate;
    private final String topic;

    public KafkaPaymentEventPublisher(
            KafkaTemplate<String, PaymentEvent> paymentEventKafkaTemplate,
            @Value("${bidflow.kafka.topics.payment-events}") String topic
    ) {
        this.kafkaTemplate = paymentEventKafkaTemplate;
        this.topic = topic;
    }

    @Override
    public void publishCompleted(Payment payment) {
        kafkaTemplate.send(topic, payment.getOrderId().toString(), new PaymentEvent(
                "PAYMENT_COMPLETED",
                payment.getId(),
                payment.getOrderId(),
                payment.getAuctionId(),
                payment.getBuyerId(),
                payment.getSellerId(),
                payment.getAmount().amount(),
                payment.getGatewayReference(),
                null,
                Instant.now()
        ));
    }

    @Override
    public void publishFailed(Payment payment, String reason) {
        kafkaTemplate.send(topic, payment.getOrderId().toString(), new PaymentEvent(
                "PAYMENT_FAILED",
                payment.getId(),
                payment.getOrderId(),
                payment.getAuctionId(),
                payment.getBuyerId(),
                payment.getSellerId(),
                payment.getAmount().amount(),
                null,
                reason,
                Instant.now()
        ));
    }
}
