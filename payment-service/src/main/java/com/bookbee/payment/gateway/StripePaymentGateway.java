package com.bookbee.payment.gateway;

import com.bookbee.payment.exception.ApiException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * Talks to the Stripe REST API (Payment Intents) using plain HTTP.
 *
 * <p>When no secret key is configured ({@code stripe.secret-key} is empty) the gateway
 * runs in mock mode and simulates payments so the whole flow can be developed and
 * demoed without a Stripe account.</p>
 */
@Component
public class StripePaymentGateway implements PaymentGateway {

    private static final Logger log = LoggerFactory.getLogger(StripePaymentGateway.class);
    private static final String STRIPE_API = "https://api.stripe.com";

    private final ObjectMapper objectMapper;
    private final RestClient restClient;
    private final String secretKey;
    private final String webhookSecret;
    private final boolean mock;

    /** In-memory status store used only in mock mode. */
    private final Map<String, String> mockStatuses = new ConcurrentHashMap<>();

    public StripePaymentGateway(ObjectMapper objectMapper,
                                @Value("${stripe.secret-key:}") String secretKey,
                                @Value("${stripe.webhook-secret:}") String webhookSecret) {
        this.objectMapper = objectMapper;
        this.secretKey = secretKey == null ? "" : secretKey.trim();
        this.webhookSecret = webhookSecret == null ? "" : webhookSecret.trim();
        this.mock = this.secretKey.isEmpty() || this.secretKey.contains("PLACEHOLDER");
        this.restClient = RestClient.builder().baseUrl(STRIPE_API).build();
        if (mock) {
            log.warn("STRIPE_SECRET_KEY not set - payment-service is running in MOCK mode "
                    + "(all payments are simulated)");
        }
    }

    @Override
    public boolean isMock() {
        return mock;
    }

    @Override
    public IntentResult createIntent(String orderId, long amountCents, String currency, String buyerEmail) {
        if (mock) {
            String ref = "pi_mock_" + UUID.randomUUID().toString().replace("-", "");
            String clientSecret = ref + "_secret_" + UUID.randomUUID().toString().substring(0, 8);
            mockStatuses.put(ref, "requires_confirmation");
            return new IntentResult(ref, clientSecret, "requires_confirmation");
        }

        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("amount", String.valueOf(amountCents));
        form.add("currency", currency);
        form.add("metadata[order_id]", orderId);
        form.add("automatic_payment_methods[enabled]", "true");
        if (buyerEmail != null && !buyerEmail.isBlank()) {
            form.add("receipt_email", buyerEmail);
        }
        JsonNode response = post("/v1/payment_intents", form);
        return new IntentResult(
                text(response, "id"),
                text(response, "client_secret"),
                text(response, "status"));
    }

    @Override
    public String confirm(String providerRef, String paymentMethodId) {
        if (mock) {
            if (paymentMethodId != null && paymentMethodId.toLowerCase().contains("decline")) {
                mockStatuses.put(providerRef, "payment_failed");
                return "payment_failed";
            }
            mockStatuses.put(providerRef, "succeeded");
            return "succeeded";
        }

        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("payment_method", paymentMethodId);
        JsonNode response = post("/v1/payment_intents/" + providerRef + "/confirm", form);
        return text(response, "status");
    }

    @Override
    public String retrieveStatus(String providerRef) {
        if (mock) {
            return mockStatuses.getOrDefault(providerRef, "requires_payment_method");
        }
        try {
            JsonNode response = restClient.get()
                    .uri("/v1/payment_intents/{ref}", providerRef)
                    .header("Authorization", basicAuth())
                    .retrieve()
                    .body(JsonNode.class);
            return response == null ? "requires_payment_method" : text(response, "status");
        } catch (RestClientResponseException e) {
            throw stripeError(e);
        }
    }

    @Override
    public void cancel(String providerRef) {
        if (mock) {
            mockStatuses.put(providerRef, "canceled");
            return;
        }
        try {
            restClient.post()
                    .uri("/v1/payment_intents/{ref}/cancel", providerRef)
                    .header("Authorization", basicAuth())
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(new LinkedMultiValueMap<String, String>())
                    .retrieve()
                    .body(Void.class);
        } catch (RestClientResponseException e) {
            log.warn("Could not cancel Stripe payment intent {}: {}", providerRef, e.getMessage());
        }
    }

    @Override
    public boolean verifySignature(String payload, String signatureHeader) {
        if (mock) {
            return true;
        }
        if (webhookSecret.isEmpty()) {
            log.warn("STRIPE_WEBHOOK_SECRET not set - accepting webhook without signature verification");
            return true;
        }
        if (signatureHeader == null || signatureHeader.isBlank()) {
            return false;
        }
        try {
            long timestamp = -1;
            String v1 = null;
            for (String part : signatureHeader.split(",")) {
                String[] kv = part.trim().split("=", 2);
                if (kv.length != 2) {
                    continue;
                }
                if ("t".equals(kv[0])) {
                    timestamp = Long.parseLong(kv[1]);
                } else if ("v1".equals(kv[0])) {
                    v1 = kv[1];
                }
            }
            if (timestamp < 0 || v1 == null) {
                return false;
            }
            // Reject events older than 5 minutes to limit replay attacks
            if (Math.abs(System.currentTimeMillis() / 1000 - timestamp) > 300) {
                return false;
            }
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(webhookSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] digest = mac.doFinal((timestamp + "." + payload).getBytes(StandardCharsets.UTF_8));
            // Stripe encodes the v1 signature as lowercase hex
            String expected = java.util.HexFormat.of().formatHex(digest);
            return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                    v1.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            log.error("Webhook signature verification failed", e);
            return false;
        }
    }

    // ---------- helpers ----------

    private JsonNode post(String path, MultiValueMap<String, String> form) {
        try {
            return restClient.post()
                    .uri(path)
                    .header("Authorization", basicAuth())
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(JsonNode.class);
        } catch (RestClientResponseException e) {
            throw stripeError(e);
        }
    }

    private String basicAuth() {
        String raw = secretKey + ":";
        return "Basic " + Base64.getEncoder().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    private ApiException stripeError(RestClientResponseException e) {
        String message = "Stripe request failed";
        try {
            JsonNode node = objectMapper.readTree(e.getResponseBodyAsString());
            if (node.hasNonNull("error") && node.get("error").hasNonNull("message")) {
                message = node.get("error").get("message").asText();
            }
        } catch (Exception ignored) {
            // keep the generic message
        }
        log.error("Stripe API error: {}", message);
        return new ApiException(HttpStatus.BAD_GATEWAY, message);
    }

    private String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }
}
