package com.bookworm.bookstore.cart.dto;

import com.bookworm.bookstore.common.dto.PriceSummaryResponse;

import java.time.Instant;
import java.util.List;

/** openapi {@code Cart}. */
public record CartResponse(List<CartItemResponse> items, int totalQuantity, PriceSummaryResponse summary,
                           Instant updatedAt) {
}
