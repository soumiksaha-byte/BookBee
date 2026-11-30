package com.bookbee.payment.service;

import com.bookbee.payment.clients.OrderClient;
import com.bookbee.payment.dto.ConfirmRequest;
import com.bookbee.payment.dto.MarkPaidRequest;
import com.bookbee.payment.dto.PaymentFailedRequest;
import com.bookbee.payment.dto.PaymentIntentRequest;
import com.bookbee.payment.dto.PaymentIntentResponse;
import com.bookbee.payment.dto.PaymentResponse;
import com.bookbee.payment.exception.ApiException;
import com.bookbee.payment.gateway.PaymentGateway;
import com.bookbee.payment.gateway.StripePaymentGateway;
import com.bookbee.payment.model.Payment;
import com.bookbee.payment.model.PaymentStatus;
import com.bookbee.payment.repository.PaymentRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.RoundingMode;
import java.util.List;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;

@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private final PaymentRepository paymentRepository;
    private final PaymentGateway paymentGateway;
    private final OrderClient orderClient;
    private final ObjectMapper objectMapper;

    public PaymentService(PaymentRepository paymentRepository,
                          StripePaymentGateway paymentGateway,
                          OrderClient orderClient,
                          ObjectMapper objectMapper) {
        this.paymentRepository = paymentRepository;
        this.paymentGateway = paymentGateway;
        this.orderClient = orderClient;
        this.objectMapper = objectMapper;
    }

    // ---------- Internal: called by order-service ----------

    public PaymentIntentResponse createIntent(PaymentIntentRequest request) {
        Payment payment = new Payment();
        payment.setOrderId(request.orderId());
        payment.setBuyerId(request.buyerId());
        payment.setBuyerEmail(request.buyerEmail());
        payment.setAmount(request.amount());
        payment.setCurrency(request.currency() == null || request.currency().isBlank()
                ? "usd" : request.currency().toLowerCase(Locale.ROOT));
        payment.setStatus(PaymentStatus.REQUIRES_PAYMENT);
        payment = paymentRepository.save(payment);

        long amountCents = request.amount()
                .movePointRight(2)
                .setScale(0, RoundingMode.HALF_UP)
                .longValue();

        PaymentGateway.IntentResult result = paymentGateway.createIntent(
                String.valueOf(request.orderId()), amountCents, payment.getCurrency(), request.buyerEmail());

        payment.setProviderRef(result.providerRef());
        payment.setClientSecret(result.clientSecret());
        payment.setStatus(mapStatus(result.status()));
        payment = paymentRepository.save(payment);

        return new PaymentIntentResponse(
                payment.getId(),
                payment.getOrderId(),
                payment.getClientSecret(),
                payment.getProviderRef(),
                payment.getStatus().name(),
                payment.getAmount(),
                payment.getCurrency());
    }

    /** Cancels the payment of an order (best effort - used when an order is cancelled). */
    public void cancelForOrder(Long orderId) {
        paymentRepository.findFirstByOrderIdOrderByCreatedAtDesc(orderId).ifPresent(payment -> {
            if (payment.getStatus() == PaymentStatus.SUCCEEDED || payment.getProviderRef() == null) {
                return;
            }
            try {
                paymentGateway.cancel(payment.getProviderRef());
                payment.setStatus(PaymentStatus.CANCELED);
                paymentRepository.save(payment);
            } catch (Exception e) {
                log.warn("Could not cancel payment {} for order {}: {}",
                        payment.getId(), orderId, e.getMessage());
            }
        });
    }

    // ---------- Buyer ----------

    public PaymentResponse confirm(Long paymentId, Jwt jwt, ConfirmRequest request) {
        Payment payment = loadOwned(paymentId, jwt);
        if (payment.getStatus() == PaymentStatus.SUCCEEDED) {
            return PaymentResponse.from(payment);
        }
        if (payment.getProviderRef() == null) {
            throw new ApiException(HttpStatus.CONFLICT, "Payment is not initialized");
        }
        String paymentMethodId = request == null ? null : request.paymentMethodId();
        if (!paymentGateway.isMock() && (paymentMethodId == null || paymentMethodId.isBlank())) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "paymentMethodId is required (create it with Stripe.js first)");
        }

        String rawStatus;
        try {
            rawStatus = paymentGateway.confirm(payment.getProviderRef(), paymentMethodId);
        } catch (ApiException e) {
            // The provider rejected the confirmation (e.g. card declined)
            payment.setStatus(PaymentStatus.FAILED);
            payment.setFailureReason(e.getMessage());
            payment = paymentRepository.save(payment);
            notifyPaymentFailed(payment, e.getMessage());
            throw e;
        }
        return sync(payment, rawStatus, null);
    }

    /** Re-reads the payment status from the provider (useful after Stripe.js confirm). */
    public PaymentResponse verify(Long paymentId, Jwt jwt) {
        Payment payment = loadOwned(paymentId, jwt);
        if (payment.getStatus() == PaymentStatus.SUCCEEDED) {
            return PaymentResponse.from(payment);
        }
        if (payment.getProviderRef() == null) {
            throw new ApiException(HttpStatus.CONFLICT, "Payment is not initialized");
        }
        String rawStatus = paymentGateway.retrieveStatus(payment.getProviderRef());
        return sync(payment, rawStatus, null);
    }

    public PaymentResponse get(Long paymentId, Jwt jwt) {
        return PaymentResponse.from(loadOwned(paymentId, jwt));
    }

    public PaymentResponse byOrder(Long orderId, Jwt jwt) {
        Payment payment = paymentRepository.findFirstByOrderIdOrderByCreatedAtDesc(orderId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Payment not found"));
        assertCanView(payment, jwt);
        return PaymentResponse.from(payment);
    }

    public List<PaymentResponse> byBuyer(Long buyerId) {
        return paymentRepository.findByBuyerIdOrderByCreatedAtDesc(buyerId).stream()
                .map(PaymentResponse::from)
                .toList();
    }

    // ---------- Webhook ----------

    public void handleWebhook(String payload, String signatureHeader) {
        if (!paymentGateway.verifySignature(payload, signatureHeader)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid webhook signature");
        }
        JsonNode event;
        try {
            event = objectMapper.readTree(payload);
        } catch (Exception e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Malformed webhook payload");
        }
        String type = event.path("type").asText("");
        JsonNode object = event.path("data").path("object");
        String providerRef = object.path("id").asText(null);
        if (providerRef == null || providerRef.isBlank()) {
            return;
        }

        paymentRepository.findFirstByProviderRef(providerRef).ifPresent(payment -> {
            switch (type) {
                case "payment_intent.succeeded" -> {
                    sync(payment, "succeeded", null);
                    log.info("Webhook: payment {} succeeded for order {}", payment.getId(),
                            payment.getOrderId());
                }
                case "payment_intent.payment_failed" -> {
                    String reason = object.path("last_payment_error").path("message")
                            .asText("Payment failed");
                    sync(payment, "payment_failed", reason);
                    log.warn("Webhook: payment {} failed for order {}: {}",
                            payment.getId(), payment.getOrderId(), reason);
                }
                default -> log.debug("Ignoring webhook event type {}", type);
            }
        });
    }

    // ---------- Helpers ----------

    private Payment sync(Payment payment, String rawStatus, String failureReason) {
        PaymentStatus status = mapStatus(rawStatus);
        payment.setStatus(status);
        if (failureReason != null && !failureReason.isBlank()) {
            payment.setFailureReason(failureReason);
        }
        payment = paymentRepository.save(payment);

        if (status == PaymentStatus.SUCCEEDED) {
            notifyPaymentPaid(payment);
        } else if (status == PaymentStatus.FAILED || status == PaymentStatus.CANCELED) {
            notifyPaymentFailed(payment, failureReason);
        }
        return PaymentResponse.from(payment);
    }

    private void notifyPaymentPaid(Payment payment) {
        try {
            orderClient.markPaid(payment.getOrderId(), new MarkPaidRequest(payment.getId()));
        } catch (Exception e) {
            log.error("Could not notify order-service that order {} was paid "
                    + "(will be retried on verify/webhook)", payment.getOrderId(), e);
        }
    }

    private void notifyPaymentFailed(Payment payment, String reason) {
        try {
            orderClient.markPaymentFailed(payment.getOrderId(),
                    new PaymentFailedRequest(payment.getId(), reason));
        } catch (Exception e) {
            log.error("Could not notify order-service that payment of order {} failed",
                    payment.getOrderId(), e);
        }
    }

    private PaymentStatus mapStatus(String raw) {
        if (raw == null || raw.isBlank()) {
            return PaymentStatus.REQUIRES_PAYMENT;
        }
        return switch (raw) {
            case "succeeded" -> PaymentStatus.SUCCEEDED;
            case "canceled" -> PaymentStatus.CANCELED;
            case "processing" -> PaymentStatus.PROCESSING;
            case "requires_action", "requires_confirmation", "requires_payment_method",
                    "requires_source", "requires_redirect" -> PaymentStatus.REQUIRES_PAYMENT;
            default -> PaymentStatus.FAILED;
        };
    }

    private Payment loadOwned(Long paymentId, Jwt jwt) {
        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Payment not found"));
        assertCanView(payment, jwt);
        return payment;
    }

    private void assertCanView(Payment payment, Jwt jwt) {
        boolean isOwner = payment.getBuyerId() != null
                && payment.getBuyerId().equals(Long.parseLong(jwt.getSubject()));
        boolean isAdmin = "ADMIN".equalsIgnoreCase(jwt.getClaimAsString("role"));
        if (!isOwner && !isAdmin) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Payment not found");
        }
    }

    /** Tells the frontend whether Stripe.js is needed (false in mock mode). */
    public boolean isMockMode() {
        return paymentGateway.isMock();
    }
}
