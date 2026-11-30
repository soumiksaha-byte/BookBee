package com.bookbee.payment.dto;

import com.bookbee.payment.model.Payment;
import com.bookbee.payment.model.PaymentStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record PaymentResponse(
        Long id,
        Long orderId,
        Long buyerId,
        BigDecimal amount,
        String currency,
        PaymentStatus status,
        String clientSecret,
        String providerRef,
        String failureReason,
        LocalDateTime createdAt) {

    public static PaymentResponse from(Payment payment) {
        return new PaymentResponse(
                payment.getId(),
                payment.getOrderId(),
                payment.getBuyerId(),
                payment.getAmount(),
                payment.getCurrency(),
                payment.getStatus(),
                payment.getClientSecret(),
                payment.getProviderRef(),
                payment.getFailureReason(),
                payment.getCreatedAt());
    }
}
