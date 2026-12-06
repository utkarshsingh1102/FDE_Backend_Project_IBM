package com.bookworm.bookstore.order.domain;

import java.util.EnumSet;
import java.util.Set;

/**
 * Order lifecycle (02-data-model §3.1, BR-ORD-1).
 * <pre>
 * PENDING_PAYMENT -> CONFIRMED | CANCELLED
 * CONFIRMED       -> SHIPPED | CANCELLED
 * SHIPPED         -> DELIVERED
 * DELIVERED       -> RETURN_REQUESTED
 * RETURN_REQUESTED-> RETURNED
 * </pre>
 */
public enum OrderStatus {
    PENDING_PAYMENT,
    CONFIRMED,
    SHIPPED,
    DELIVERED,
    CANCELLED,
    RETURN_REQUESTED,
    RETURNED;

    private static final Set<OrderStatus> PAID = EnumSet.of(CONFIRMED, SHIPPED, DELIVERED, RETURN_REQUESTED, RETURNED);

    public boolean canTransitionTo(OrderStatus target) {
        if (target == null) {
            return false;
        }
        return switch (this) {
            case PENDING_PAYMENT -> target == CONFIRMED || target == CANCELLED;
            case CONFIRMED -> target == SHIPPED || target == CANCELLED;
            case SHIPPED -> target == DELIVERED;
            case DELIVERED -> target == RETURN_REQUESTED;
            case RETURN_REQUESTED -> target == RETURNED;
            case CANCELLED, RETURNED -> false;
        };
    }

    /** CONFIRMED, SHIPPED, DELIVERED, RETURN_REQUESTED, RETURNED (payment was successful at some point). */
    public boolean isPaid() {
        return PAID.contains(this);
    }

    public static Set<OrderStatus> paidStatuses() {
        return EnumSet.copyOf(PAID);
    }
}
