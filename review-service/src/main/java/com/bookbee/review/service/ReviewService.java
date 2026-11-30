package com.bookbee.review.service;

import com.bookbee.review.clients.OrderClient;
import com.bookbee.review.dto.PageResponse;
import com.bookbee.review.dto.ReviewRequest;
import com.bookbee.review.dto.ReviewResponse;
import com.bookbee.review.dto.ReviewSummary;
import com.bookbee.review.dto.ReviewUpdateRequest;
import com.bookbee.review.exception.ApiException;
import com.bookbee.review.model.Review;
import com.bookbee.review.repository.ReviewRepository;
import feign.FeignException;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;

@Service
public class ReviewService {

    private static final Logger log = LoggerFactory.getLogger(ReviewService.class);

    private final ReviewRepository reviewRepository;
    private final OrderClient orderClient;

    public ReviewService(ReviewRepository reviewRepository, OrderClient orderClient) {
        this.reviewRepository = reviewRepository;
        this.orderClient = orderClient;
    }

    // ---------- Public ----------

    public PageResponse<ReviewResponse> listForBook(Long bookId, int page, int size) {
        PageRequest pageable = PageRequest.of(Math.max(page, 0), clampSize(size),
                Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<ReviewResponse> result =
                reviewRepository.findByBookIdOrderByCreatedAtDesc(bookId, pageable).map(ReviewResponse::from);
        return PageResponse.from(result);
    }

    public ReviewSummary summary(Long bookId) {
        Double average = reviewRepository.averageRating(bookId);
        long count = reviewRepository.countByBookId(bookId);
        double avg = average == null ? 0.0 : Math.round(average * 10.0) / 10.0;
        return new ReviewSummary(bookId, avg, count);
    }

    // ---------- Buyer ----------

    public ReviewResponse create(ReviewRequest request, Jwt jwt) {
        Long buyerId = Long.parseLong(jwt.getSubject());

        boolean purchased;
        try {
            purchased = Boolean.TRUE.equals(orderClient.hasPurchased(request.bookId(), buyerId));
        } catch (FeignException e) {
            log.error("Could not verify purchase for buyer {} and book {}",
                    buyerId, request.bookId(), e);
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Could not verify your purchase for this book. Please try again later.");
        }
        if (!purchased) {
            throw new ApiException(HttpStatus.FORBIDDEN,
                    "You can only review books you have purchased");
        }
        if (reviewRepository.findByBookIdAndBuyerId(request.bookId(), buyerId).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "You have already reviewed this book. Use PUT to update your review.");
        }

        Review review = new Review();
        review.setBookId(request.bookId());
        review.setBuyerId(buyerId);
        review.setBuyerName(jwt.getClaimAsString("name"));
        review.setRating(request.rating());
        review.setComment(request.comment());
        return ReviewResponse.from(reviewRepository.save(review));
    }

    public ReviewResponse update(Long reviewId, ReviewUpdateRequest request, Jwt jwt) {
        Review review = loadOwned(reviewId, jwt);
        review.setRating(request.rating());
        review.setComment(request.comment());
        return ReviewResponse.from(reviewRepository.save(review));
    }

    public void delete(Long reviewId, Jwt jwt) {
        Review review = loadOwned(reviewId, jwt);
        reviewRepository.delete(review);
    }

    public List<ReviewResponse> myReviews(Long buyerId) {
        return reviewRepository.findByBuyerIdOrderByCreatedAtDesc(buyerId).stream()
                .map(ReviewResponse::from)
                .toList();
    }

    // ---------- Helpers ----------

    private Review loadOwned(Long reviewId, Jwt jwt) {
        Review review = reviewRepository.findById(reviewId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Review not found"));
        Long buyerId = Long.parseLong(jwt.getSubject());
        boolean isAdmin = "ADMIN".equalsIgnoreCase(jwt.getClaimAsString("role"));
        if (!review.getBuyerId().equals(buyerId) && !isAdmin) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Review not found");
        }
        return review;
    }

    private int clampSize(int size) {
        if (size < 1) {
            return 10;
        }
        return Math.min(size, 50);
    }
}
