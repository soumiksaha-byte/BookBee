package com.bookbee.order.dto;

import com.bookbee.order.model.Order;
import com.bookbee.order.model.OrderStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record OrderResponse(
        Long id,
        String orderNumber,
        Long buyerId,
        String buyerEmail,
        String buyerName,
        List<OrderItemResponse> items,
        BigDecimal totalAmount,
        String currency,
        OrderStatus status,
        Long paymentId,
        String paymentClientSecret,
        String shippingAddress,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {

    public static OrderResponse from(Order order) {
        return new OrderResponse(
                order.getId(),
                order.getOrderNumber(),
                order.getBuyerId(),
                order.getBuyerEmail(),
                order.getBuyerName(),
                order.getItems().stream().map(item -> new OrderItemResponse(
                        item.getBookId(),
                        item.getTitle(),
                        item.getAuthor(),
                        item.getUnitPrice(),
                        item.getQuantity(),
                        item.getUnitPrice().multiply(BigDecimal.valueOf(item.getQuantity())),
                        item.getSellerId())).toList(),
                order.getTotalAmount(),
                order.getCurrency(),
                order.getStatus(),
                order.getPaymentId(),
                order.getPaymentClientSecret(),
                order.getShippingAddress(),
                order.getCreatedAt(),
                order.getUpdatedAt());
    }
}
