package com.bookworm.bookstore.wishlist.repository;

import com.bookworm.bookstore.wishlist.domain.AuthorFollow;

import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AuthorFollowRepository extends JpaRepository<AuthorFollow, Long> {

    List<AuthorFollow> findByUserIdOrderByCreatedAtDesc(Long userId);

    boolean existsByUserIdAndAuthorId(Long userId, Long authorId);

    @Transactional
    long deleteByUserIdAndAuthorId(Long userId, Long authorId);

    long countByAuthorId(Long authorId);
}
