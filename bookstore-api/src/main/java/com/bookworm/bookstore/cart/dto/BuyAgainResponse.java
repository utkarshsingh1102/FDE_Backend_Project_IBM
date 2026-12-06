package com.bookworm.bookstore.cart.dto;

import java.util.List;

/** openapi {@code BuyAgainResponse}. */
public record BuyAgainResponse(CartResponse cart, List<Long> addedBookIds, List<SkippedItem> skipped) {

    /** {@code reason} ∈ OUT_OF_STOCK, UNAVAILABLE, QUANTITY_LIMIT_EXCEEDED. */
    public record SkippedItem(Long bookId, String reason) {
    }
}
