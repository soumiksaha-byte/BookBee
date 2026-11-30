package com.bookbee.payment.dto;

import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record PaymentIntentRequest(
        @NotNull(message = "orderId is required")
        Long orderId,

        @NotNull(message = "amount is required")
        BigDecimal amount,

        String currency,

        String buyerEmail,

        Long buyerId) {
}
