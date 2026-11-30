package com.bookbee.review.dto;

public record ReviewSummary(
        Long bookId,
        double averageRating,
        long totalReviews) {
}
