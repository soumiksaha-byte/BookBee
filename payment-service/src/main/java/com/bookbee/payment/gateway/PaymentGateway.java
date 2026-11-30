package com.bookbee.payment.gateway;

/** Payment provider abstraction. */
public interface PaymentGateway {

    /** True when no Stripe key is configured and payments are simulated. */
    boolean isMock();

    IntentResult createIntent(String orderId, long amountCents, String currency, String buyerEmail);

    /** Confirms the intent and returns the provider's raw status (e.g. "succeeded"). */
    String confirm(String providerRef, String paymentMethodId);

    String retrieveStatus(String providerRef);

    void cancel(String providerRef);

    /** Verifies a Stripe webhook signature; always true in mock mode. */
    boolean verifySignature(String payload, String signatureHeader);

    record IntentResult(String providerRef, String clientSecret, String status) {
    }
}
