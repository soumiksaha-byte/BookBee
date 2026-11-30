package com.bookbee.payment.dto;

/**
 * paymentMethodId comes from Stripe.js (stripe.createPaymentMethod) in real mode.
 * In mock mode it may be omitted; pass a value containing "decline" to simulate a decline.
 */
public record ConfirmRequest(String paymentMethodId) {
}
