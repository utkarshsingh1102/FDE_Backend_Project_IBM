package com.bookworm.bookstore.common.events;

import java.math.BigDecimal;

/** Published by WP7 {@code PaymentService.complete} when the simulated gateway succeeds. */
public record PaymentSucceededEvent(Long paymentId, Long orderId, Long userId, BigDecimal amount) {
}
