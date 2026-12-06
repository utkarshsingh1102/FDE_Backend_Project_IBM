package com.bookworm.bookstore.cart.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** openapi {@code UpdateCartItemRequest}. Values above the policy limit are rejected with 422, not 400. */
public record UpdateCartItemRequest(@NotNull @Min(1) Integer quantity) {
}
