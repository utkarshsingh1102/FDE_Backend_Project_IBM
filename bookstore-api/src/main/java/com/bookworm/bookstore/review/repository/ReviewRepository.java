package com.bookworm.bookstore.review.repository;

import com.bookworm.bookstore.review.domain.Review;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ReviewRepository extends JpaRepository<Review, Long> {

    Page<Review> findByBookIdOrderByCreatedAtDesc(Long bookId, Pageable pageable);

    boolean existsByBookIdAndUserId(Long bookId, Long userId);

    Optional<Review> findByIdAndUserId(Long id, Long userId);
}
