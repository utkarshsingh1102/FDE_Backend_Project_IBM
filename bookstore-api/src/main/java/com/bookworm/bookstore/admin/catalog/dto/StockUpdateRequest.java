package com.bookworm.bookstore.admin.catalog.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** openapi {@code StockUpdateRequest}. */
public record StockUpdateRequest(@NotNull @Min(0) Integer stockQuantity) {
}
