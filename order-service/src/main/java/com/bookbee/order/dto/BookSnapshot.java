package com.bookbee.order.dto;

import java.math.BigDecimal;

public record BookSnapshot(
        Long bookId,
        String title,
        String author,
        BigDecimal price,
        String currency,
        int stockQuantity,
        Long sellerId) {
}
