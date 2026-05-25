package com.bidflow.payment.application.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record CreatePaymentCommand(
        UUID orderId,
        UUID auctionId,
        String buyerId,
        String sellerId,
        BigDecimal amount
) {
}
