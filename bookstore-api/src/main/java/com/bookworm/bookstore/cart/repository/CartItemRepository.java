package com.bookworm.bookstore.cart.repository;

import com.bookworm.bookstore.cart.domain.CartItem;

import org.springframework.data.jpa.repository.JpaRepository;

public interface CartItemRepository extends JpaRepository<CartItem, Long> {
}
