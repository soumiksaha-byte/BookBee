package com.bookbee.order.clients;

import com.bookbee.order.dto.PaymentIntentRequest;
import com.bookbee.order.dto.PaymentIntentResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

@FeignClient(name = "payment-service")
public interface PaymentClient {

    @PostMapping("/api/payments/internal/intent")
    PaymentIntentResponse createIntent(@RequestBody PaymentIntentRequest request);

    @PostMapping("/api/payments/internal/order/{orderId}/cancel")
    void cancelPaymentForOrder(@PathVariable("orderId") Long orderId);
}
