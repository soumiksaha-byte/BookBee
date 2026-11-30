package com.bookbee.order.dto;

import jakarta.validation.constraints.NotEmpty;
import java.util.List;

public record CreateOrderRequest(
        @NotEmpty(message = "Order must contain at least one item")
        List<OrderItemRequest> items,

        String shippingAddress) {
}
