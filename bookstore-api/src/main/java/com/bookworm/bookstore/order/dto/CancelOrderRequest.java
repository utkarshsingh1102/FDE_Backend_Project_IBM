package com.bookworm.bookstore.order.dto;

import jakarta.validation.constraints.Size;

/** openapi {@code CancelOrderRequest} (body optional). */
public record CancelOrderRequest(@Size(max = 255) String reason) {
}
