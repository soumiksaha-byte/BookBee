package com.bookbee.payment.dto;

public record PaymentFailedRequest(Long paymentId, String reason) {
}
