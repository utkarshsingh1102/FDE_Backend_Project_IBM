package com.bookworm.bookstore.common.events;

import com.bookworm.bookstore.order.domain.OrderStatus;

import java.time.Instant;

/** Published by WP6 {@code OrderStatusService.transition} (the only place that changes {@code orders.status}). */
public record OrderStatusChangedEvent(Long orderId, Long userId, OrderStatus from, OrderStatus to, Instant at) {
}
