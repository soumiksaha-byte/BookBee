package com.bookbee.review.repository;

import com.bookbee.review.model.Review;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReviewRepository extends JpaRepository<Review, Long> {

    Page<Review> findByBookIdOrderByCreatedAtDesc(Long bookId, Pageable pageable);

    List<Review> findByBuyerIdOrderByCreatedAtDesc(Long buyerId);

    Optional<Review> findByBookIdAndBuyerId(Long bookId, Long buyerId);

    @Query("SELECT AVG(r.rating) FROM Review r WHERE r.bookId = :bookId")
    Double averageRating(@Param("bookId") Long bookId);

    long countByBookId(Long bookId);
}
