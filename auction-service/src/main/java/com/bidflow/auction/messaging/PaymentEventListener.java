package com.bidflow.auction.messaging;

import com.bidflow.auction.service.OrderService;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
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
            groupId = CONSUMER_GROUP,
            containerFactory = "paymentEventKafkaListenerContainerFactory"
    )
    public void onPaymentEvent(ConsumerRecord<String, PaymentEvent> record) {
        idempotency.processOnce(CONSUMER_GROUP, record, () -> {
            var event = record.value();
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
