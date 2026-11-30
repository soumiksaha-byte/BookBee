package com.bookbee.review.dto;

import com.bookbee.review.model.Review;
import java.time.LocalDateTime;

public record ReviewResponse(
        Long id,
        Long bookId,
        Long buyerId,
        String buyerName,
        int rating,
        String comment,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {

    public static ReviewResponse from(Review review) {
        return new ReviewResponse(
                review.getId(),
                review.getBookId(),
                review.getBuyerId(),
                review.getBuyerName(),
                review.getRating(),
                review.getComment(),
                review.getCreatedAt(),
                review.getUpdatedAt());
    }
}
