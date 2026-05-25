package com.bidflow.auction.messaging;

import com.bidflow.auction.service.OrderService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class PaymentEventListener {

    private static final Logger log = LoggerFactory.getLogger(PaymentEventListener.class);

    private final OrderService orderService;

    public PaymentEventListener(OrderService orderService) {
        this.orderService = orderService;
    }

    @KafkaListener(
            topics = "${bidflow.kafka.topics.payment-events}",
            groupId = "auction-service-payments",
            containerFactory = "paymentEventKafkaListenerContainerFactory"
    )
    public void onPaymentEvent(PaymentEvent event) {
        if (!"PAYMENT_COMPLETED".equals(event.eventType())) {
            return;
        }
        if (event.orderId() == null) {
            log.warn("Skipping PAYMENT_COMPLETED without orderId");
            return;
        }
        orderService.markPaidFromPayment(event.orderId());
        log.info("Order {} marked paid from payment {}", event.orderId(), event.paymentId());
    }
}
