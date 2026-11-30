package com.bookbee.order.controller;

import com.bookbee.order.dto.MarkPaidRequest;
import com.bookbee.order.dto.PaymentFailedRequest;
import com.bookbee.order.service.OrderService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Internal endpoints consumed by other services via service-to-service calls.
 * Guarded by the X-Internal-Key header (see InternalKeyFilter).
 */
@RestController
@RequestMapping("/api/orders/internal")
public class InternalOrderController {

    private final OrderService orderService;

    public InternalOrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping("/{orderId}/paid")
    public void markPaid(@PathVariable Long orderId, @RequestBody MarkPaidRequest request) {
        orderService.markPaid(orderId, request);
    }

    @PostMapping("/{orderId}/payment-failed")
    public void markPaymentFailed(@PathVariable Long orderId, @RequestBody PaymentFailedRequest request) {
        orderService.markPaymentFailed(orderId, request);
    }

    /** Used by review-service to ensure only buyers who bought the book can review it. */
    @GetMapping("/purchased")
    public Boolean hasPurchased(@RequestParam("bookId") Long bookId,
                                @RequestParam("buyerId") Long buyerId) {
        return orderService.hasPurchased(bookId, buyerId);
    }
}
