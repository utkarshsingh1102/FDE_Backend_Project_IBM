package com.bookworm.bookstore.cart.repository;

import com.bookworm.bookstore.cart.domain.Cart;

import org.springframework.data.jpa.repository.EntityGraph;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface CartRepository extends JpaRepository<Cart, Long> {

    @EntityGraph(attributePaths = {"items", "items.book"})
    Optional<Cart> findByUserId(Long userId);
}
