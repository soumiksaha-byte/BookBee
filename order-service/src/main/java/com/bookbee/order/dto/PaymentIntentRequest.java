package com.bookbee.order.dto;

import java.math.BigDecimal;

public record PaymentIntentRequest(
        Long orderId,
        BigDecimal amount,
        String currency,
        String buyerEmail,
        Long buyerId) {
}
