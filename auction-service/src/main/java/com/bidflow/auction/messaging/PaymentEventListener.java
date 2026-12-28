package com.bidflow.auction.messaging;

import com.bidflow.auction.service.OrderService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.listener.adapter.ConsumerRecordMetadata;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

@Component
public class PaymentEventListener {

    static final String CONSUMER_GROUP = "auction-service-payments";

    private static final Logger log = LoggerFactory.getLogger(PaymentEventListener.class);

    private final OrderService orderService;
    private final KafkaConsumerIdempotency idempotency;

    public PaymentEventListener(OrderService orderService, KafkaConsumerIdempotency idempotency) {
        this.orderService = orderService;
        this.idempotency = idempotency;
    }

    @KafkaListener(
            topics = "${bidflow.kafka.topics.payment-events}",
            groupId = CONSUMER_GROUP
    )
    public void onPaymentEvent(
            @Payload PaymentEvent event,
            @Header(name = KafkaConsumerIdempotency.EVENT_ID_HEADER, required = false) String eventId,
            ConsumerRecordMetadata metadata
    ) {
        idempotency.processOnce(CONSUMER_GROUP, eventId, metadata, () -> {
            if (!"PAYMENT_COMPLETED".equals(event.eventType())) {
                return;
            }
            if (event.orderId() == null) {
                log.warn("Skipping PAYMENT_COMPLETED without orderId");
                return;
            }
            orderService.markPaidFromPayment(event.orderId());
            log.info("Order {} marked paid from payment {}", event.orderId(), event.paymentId());
        });
    }
}
