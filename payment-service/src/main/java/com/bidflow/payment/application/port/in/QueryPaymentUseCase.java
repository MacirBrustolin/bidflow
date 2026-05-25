package com.bidflow.payment.application.port.in;

import com.bidflow.payment.application.dto.PaymentView;

import java.util.List;
import java.util.UUID;

public interface QueryPaymentUseCase {

    PaymentView getById(UUID paymentId, String userId, boolean admin);

    PaymentView getByOrderId(UUID orderId, String userId, boolean admin);

    List<PaymentView> listForBuyer(String buyerId);
}
