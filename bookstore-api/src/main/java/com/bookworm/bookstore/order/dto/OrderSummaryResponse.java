package com.bookworm.bookstore.order.dto;

import com.bookworm.bookstore.order.domain.OrderStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** openapi {@code OrderSummary} (order history row). */
public record OrderSummaryResponse(Long id, String orderNumber, Long userId, OrderStatus status, Instant placedAt,
                                   int itemCount, BigDecimal totalAmount, LocalDate estimatedDeliveryDate,
                                   List<OrderItemResponse> items, boolean canCancel, boolean canReturn) {
}
