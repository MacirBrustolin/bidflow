package com.bidflow.payment.infrastructure.messaging;

import com.bidflow.payment.application.dto.CreatePaymentCommand;
import com.bidflow.payment.application.port.in.CreatePaymentFromOrderUseCase;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class OrderCreatedKafkaListener {

    static final String CONSUMER_GROUP = "payment-service-orders";

    private static final Logger log = LoggerFactory.getLogger(OrderCreatedKafkaListener.class);

    private final CreatePaymentFromOrderUseCase createPaymentFromOrder;
    private final KafkaConsumerIdempotency idempotency;

    public OrderCreatedKafkaListener(
            CreatePaymentFromOrderUseCase createPaymentFromOrder,
            KafkaConsumerIdempotency idempotency
    ) {
        this.createPaymentFromOrder = createPaymentFromOrder;
        this.idempotency = idempotency;
    }

    @KafkaListener(
            topics = "${bidflow.kafka.topics.auction-events}",
            groupId = CONSUMER_GROUP,
            containerFactory = "auctionEventKafkaListenerContainerFactory"
    )
    public void onAuctionEvent(ConsumerRecord<String, AuctionOrderCreatedEvent> record) {
        idempotency.processOnce(CONSUMER_GROUP, record, () -> {
            var event = record.value();
            if (!"ORDER_CREATED".equals(event.eventType())) {
                return;
            }
            if (event.orderId() == null || event.winningBidderId() == null || event.currentPrice() == null) {
                log.warn("Skipping ORDER_CREATED with missing fields: orderId={}", event.orderId());
                return;
            }
            var payment = createPaymentFromOrder.create(new CreatePaymentCommand(
                    event.orderId(),
                    event.auctionId(),
                    event.winningBidderId(),
                    event.sellerId(),
                    event.currentPrice()
            ));
            log.info("Payment {} ready for order {}", payment.id(), payment.orderId());
        });
    }
}
