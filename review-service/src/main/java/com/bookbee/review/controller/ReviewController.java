package com.bookbee.review.controller;

import com.bookbee.review.dto.PageResponse;
import com.bookbee.review.dto.ReviewRequest;
import com.bookbee.review.dto.ReviewResponse;
import com.bookbee.review.dto.ReviewSummary;
import com.bookbee.review.dto.ReviewUpdateRequest;
import com.bookbee.review.service.ReviewService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/reviews")
public class ReviewController {

    private final ReviewService reviewService;

    public ReviewController(ReviewService reviewService) {
        this.reviewService = reviewService;
    }

    // ----- Public -----

    @GetMapping("/book/{bookId}")
    public PageResponse<ReviewResponse> forBook(@PathVariable Long bookId,
                                                @RequestParam(defaultValue = "0") int page,
                                                @RequestParam(defaultValue = "10") int size) {
        return reviewService.listForBook(bookId, page, size);
    }

    @GetMapping("/book/{bookId}/summary")
    public ReviewSummary summary(@PathVariable Long bookId) {
        return reviewService.summary(bookId);
    }

    // ----- Buyer -----

    @PostMapping
    public ResponseEntity<ReviewResponse> create(@AuthenticationPrincipal Jwt jwt,
                                                 @Valid @RequestBody ReviewRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(reviewService.create(request, jwt));
    }

    @PutMapping("/{id}")
    public ReviewResponse update(@AuthenticationPrincipal Jwt jwt,
                                 @PathVariable Long id,
                                 @Valid @RequestBody ReviewUpdateRequest request) {
        return reviewService.update(id, request, jwt);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        reviewService.delete(id, jwt);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/my")
    public List<ReviewResponse> myReviews(@AuthenticationPrincipal Jwt jwt) {
        return reviewService.myReviews(Long.parseLong(jwt.getSubject()));
    }
}
