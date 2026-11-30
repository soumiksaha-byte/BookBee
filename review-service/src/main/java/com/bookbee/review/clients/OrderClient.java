package com.bookbee.review.clients;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@FeignClient(name = "order-service")
public interface OrderClient {

    /** True when the buyer has actually purchased the book (paid orders only). */
    @GetMapping("/api/orders/internal/purchased")
    Boolean hasPurchased(@RequestParam("bookId") Long bookId, @RequestParam("buyerId") Long buyerId);
}
