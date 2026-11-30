package com.bookbee.catalog.dto;

import java.math.BigDecimal;

/** Immutable view of a book returned to the ordering service. */
public record BookSnapshot(
        Long bookId,
        String title,
        String author,
        BigDecimal price,
        String currency,
        int stockQuantity,
        Long sellerId) {
}
