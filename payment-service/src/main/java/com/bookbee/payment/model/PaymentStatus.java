package com.bookbee.payment.model;

public enum PaymentStatus {
    /** Waiting for the buyer to provide/confirm a payment method. */
    REQUIRES_PAYMENT,
    PROCESSING,
    SUCCEEDED,
    FAILED,
    CANCELED
}
