package com.bookworm.bookstore.order.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** openapi {@code ReturnOrderRequest}. */
public record ReturnOrderRequest(@NotBlank @Size(min = 3, max = 255) String reason) {
}
