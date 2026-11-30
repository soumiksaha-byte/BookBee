package com.bookbee.catalog.dto;

import com.bookbee.catalog.model.Book;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record BookResponse(
        Long id,
        String title,
        String author,
        String isbn,
        String description,
        BigDecimal price,
        String currency,
        int stockQuantity,
        String category,
        String imageUrl,
        Long sellerId,
        boolean active,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {

    public static BookResponse from(Book book) {
        return new BookResponse(
                book.getId(),
                book.getTitle(),
                book.getAuthor(),
                book.getIsbn(),
                book.getDescription(),
                book.getPrice(),
                book.getCurrency(),
                book.getStockQuantity(),
                book.getCategory(),
                book.getImageUrl(),
                book.getSellerId(),
                book.isActive(),
                book.getCreatedAt(),
                book.getUpdatedAt());
    }
}
