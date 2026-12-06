package com.bookworm.bookstore.order.domain;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static com.bookworm.bookstore.order.domain.OrderStatus.*;
import static org.assertj.core.api.Assertions.assertThat;

class OrderStatusTest {

    private static final Map<OrderStatus, Set<OrderStatus>> ALLOWED = Map.of(
            PENDING_PAYMENT, Set.of(CONFIRMED, CANCELLED),
            CONFIRMED, Set.of(SHIPPED, CANCELLED),
            SHIPPED, Set.of(DELIVERED),
            DELIVERED, Set.of(RETURN_REQUESTED),
            RETURN_REQUESTED, Set.of(RETURNED),
            CANCELLED, Set.of(),
            RETURNED, Set.of());

    @Test
    void fullTransitionMatrix() {
        for (OrderStatus from : values()) {
            for (OrderStatus to : values()) {
                assertThat(from.canTransitionTo(to))
                        .as("%s -> %s", from, to)
                        .isEqualTo(ALLOWED.get(from).contains(to));
            }
            assertThat(from.canTransitionTo(null)).isFalse();
        }
    }

    @Test
    void paidStatusSet() {
        assertThat(paidStatuses()).containsExactlyInAnyOrder(CONFIRMED, SHIPPED, DELIVERED, RETURN_REQUESTED, RETURNED);
        assertThat(PENDING_PAYMENT.isPaid()).isFalse();
        assertThat(CANCELLED.isPaid()).isFalse();
    }
}
