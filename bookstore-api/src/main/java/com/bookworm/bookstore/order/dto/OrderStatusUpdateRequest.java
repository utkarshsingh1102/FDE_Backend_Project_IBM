package com.bookworm.bookstore.order.dto;

import com.bookworm.bookstore.order.domain.OrderStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** openapi {@code OrderStatusUpdateRequest}; only SHIPPED, DELIVERED, CANCELLED, RETURNED are accepted (else 400). */
public record OrderStatusUpdateRequest(@NotNull OrderStatus status, @Size(max = 255) String note) {
}
