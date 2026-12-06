package com.bookworm.bookstore.wishlist.repository;

import com.bookworm.bookstore.wishlist.domain.WishlistItem;

import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface WishlistItemRepository extends JpaRepository<WishlistItem, Long> {

    List<WishlistItem> findByUserIdOrderByCreatedAtDesc(Long userId);

    Optional<WishlistItem> findByUserIdAndBookId(Long userId, Long bookId);

    @Transactional
    long deleteByUserIdAndBookId(Long userId, Long bookId);
}
