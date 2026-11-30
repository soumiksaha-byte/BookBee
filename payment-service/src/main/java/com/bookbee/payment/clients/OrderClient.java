package com.bookbee.payment.clients;

import com.bookbee.payment.dto.MarkPaidRequest;
import com.bookbee.payment.dto.PaymentFailedRequest;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

@FeignClient(name = "order-service")
public interface OrderClient {

    @PostMapping("/api/orders/internal/{orderId}/paid")
    void markPaid(@PathVariable("orderId") Long orderId, @RequestBody MarkPaidRequest request);

    @PostMapping("/api/orders/internal/{orderId}/payment-failed")
    void markPaymentFailed(@PathVariable("orderId") Long orderId, @RequestBody PaymentFailedRequest request);
}
