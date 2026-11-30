package com.bookbee.payment.controller;

import com.bookbee.payment.dto.ConfirmRequest;
import com.bookbee.payment.dto.PaymentIntentRequest;
import com.bookbee.payment.dto.PaymentIntentResponse;
import com.bookbee.payment.dto.PaymentResponse;
import com.bookbee.payment.service.PaymentService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/payments")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    /**
     * Internal: called by order-service when an order is placed.
     * Guarded by the X-Internal-Key header (see InternalKeyFilter).
     */
    @PostMapping("/internal/intent")
    public PaymentIntentResponse createIntent(@Valid @RequestBody PaymentIntentRequest request) {
        return paymentService.createIntent(request);
    }

    /** Internal: called by order-service when an order is cancelled. */
    @PostMapping("/internal/order/{orderId}/cancel")
    public void cancelForOrder(@PathVariable Long orderId) {
        paymentService.cancelForOrder(orderId);
    }

    /** Stripe webhook - signature verified against stripe.webhook-secret when configured. */
    @PostMapping("/webhook")
    public ResponseEntity<Map<String, Object>> webhook(
            @RequestBody byte[] payload,
            @org.springframework.web.bind.annotation.RequestHeader(value = "Stripe-Signature", required = false)
            String signature) {
        paymentService.handleWebhook(new String(payload, java.nio.charset.StandardCharsets.UTF_8), signature);
        return ResponseEntity.ok(Map.of("received", true));
    }

    /** Frontend feature flags: {"mock": true/false}. */
    @GetMapping("/config")
    public Map<String, Object> config() {
        return Map.of("mock", paymentService.isMockMode());
    }

    /** Confirms the payment (mock mode or server-side confirm with a paymentMethodId). */
    @PostMapping("/{id}/confirm")
    public PaymentResponse confirm(@AuthenticationPrincipal Jwt jwt,
                                   @PathVariable Long id,
                                   @RequestBody(required = false) ConfirmRequest request) {
        return paymentService.confirm(id, jwt, request);
    }

    /** Re-reads the payment status from the provider and syncs the order. */
    @PostMapping("/{id}/verify")
    public PaymentResponse verify(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return paymentService.verify(id, jwt);
    }

    @GetMapping("/{id}")
    public PaymentResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return paymentService.get(id, jwt);
    }

    @GetMapping("/order/{orderId}")
    public PaymentResponse byOrder(@AuthenticationPrincipal Jwt jwt, @PathVariable Long orderId) {
        return paymentService.byOrder(orderId, jwt);
    }

    @GetMapping("/my")
    public List<PaymentResponse> myPayments(@AuthenticationPrincipal Jwt jwt) {
        return paymentService.byBuyer(Long.parseLong(jwt.getSubject()));
    }
}
