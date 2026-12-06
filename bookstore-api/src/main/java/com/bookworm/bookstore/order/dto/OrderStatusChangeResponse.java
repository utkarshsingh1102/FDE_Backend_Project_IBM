package com.bookworm.bookstore.order.dto;

import com.bookworm.bookstore.order.domain.OrderStatus;
import com.bookworm.bookstore.order.domain.OrderStatusHistory;

import java.time.Instant;

/** openapi {@code OrderStatusChange}. */
public record OrderStatusChangeResponse(OrderStatus fromStatus, OrderStatus toStatus, String note, Instant changedAt) {

    public static OrderStatusChangeResponse from(OrderStatusHistory h) {
        return new OrderStatusChangeResponse(h.getFromStatus(), h.getToStatus(), h.getNote(), h.getChangedAt());
    }
}
