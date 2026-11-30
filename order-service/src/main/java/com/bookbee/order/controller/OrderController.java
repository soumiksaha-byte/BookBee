package com.bookbee.order.controller;

import com.bookbee.order.dto.CreateOrderRequest;
import com.bookbee.order.dto.OrderResponse;
import com.bookbee.order.model.OrderStatus;
import com.bookbee.order.service.OrderService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    // ----- Buyer -----

    @PostMapping("/orders")
    public ResponseEntity<OrderResponse> create(@AuthenticationPrincipal Jwt jwt,
                                                @Valid @RequestBody CreateOrderRequest request) {
        OrderResponse created = orderService.create(
                request,
                Long.parseLong(jwt.getSubject()),
                jwt.getClaimAsString("email"),
                jwt.getClaimAsString("name"));
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/orders/my")
    public List<OrderResponse> myOrders(@AuthenticationPrincipal Jwt jwt) {
        return orderService.myOrders(Long.parseLong(jwt.getSubject()));
    }

    @GetMapping("/orders/{id}")
    public OrderResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return orderService.get(id, Long.parseLong(jwt.getSubject()), jwt.getClaimAsString("role"));
    }

    @PutMapping("/orders/{id}/cancel")
    public OrderResponse cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return orderService.cancel(id, Long.parseLong(jwt.getSubject()));
    }

    // ----- Seller -----

    @GetMapping("/seller/orders")
    public List<OrderResponse> sellerOrders(@AuthenticationPrincipal Jwt jwt) {
        return orderService.sellerOrders(Long.parseLong(jwt.getSubject()));
    }

    // ----- Admin -----

    @GetMapping("/orders")
    public List<OrderResponse> adminList(@RequestParam(required = false) OrderStatus status) {
        return orderService.adminList(status);
    }

    @PutMapping("/orders/{id}/status")
    public OrderResponse updateStatus(@PathVariable Long id, @RequestParam OrderStatus status) {
        return orderService.updateStatus(id, status);
    }
}
