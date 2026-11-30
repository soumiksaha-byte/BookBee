package com.bookbee.order.dto;

public record PaymentFailedRequest(Long paymentId, String reason) {
}
