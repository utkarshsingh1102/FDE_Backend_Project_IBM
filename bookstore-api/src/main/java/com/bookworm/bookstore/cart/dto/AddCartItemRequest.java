package com.bookworm.bookstore.cart.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** openapi {@code AddCartItemRequest}. Quantity defaults to 1; the per-item limit is a policy rule (422). */
public record AddCartItemRequest(@NotNull Long bookId, @Min(1) Integer quantity) {

    public int quantityOrDefault() {
        return quantity == null ? 1 : quantity;
    }
}
