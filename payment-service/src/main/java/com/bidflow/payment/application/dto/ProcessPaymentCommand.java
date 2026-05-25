package com.bidflow.payment.application.dto;

import java.util.UUID;

public record ProcessPaymentCommand(UUID paymentId, String buyerId, boolean admin) {
}
