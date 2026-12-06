package com.bookworm.bookstore.cart.dto;

import com.bookworm.bookstore.catalog.domain.BookFormat;

import java.math.BigDecimal;
import java.time.LocalDate;

/** openapi {@code CartItem}. */
public record CartItemResponse(Long bookId, String title, String authorName, String coverUrl, BookFormat format,
                               BigDecimal unitPrice, int quantity, BigDecimal lineTotal, boolean inStock,
                               int availableQuantity, LocalDate estimatedDeliveryDate) {
}
