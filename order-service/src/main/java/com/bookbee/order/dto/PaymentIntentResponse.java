package com.bookbee.order.dto;

import java.math.BigDecimal;

public record PaymentIntentResponse(
        Long paymentId,
        Long orderId,
        String clientSecret,
        String providerRef,
        String status,
        BigDecimal amount,
        String currency) {
}
