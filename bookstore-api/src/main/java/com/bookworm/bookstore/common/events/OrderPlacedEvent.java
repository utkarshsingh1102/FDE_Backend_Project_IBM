package com.bookworm.bookstore.common.events;

import java.math.BigDecimal;

/** Published by WP6 {@code CheckoutService.placeOrder}. {@code couponId} is null when no coupon was applied. */
public record OrderPlacedEvent(Long orderId, Long userId, Long couponId, BigDecimal couponDiscount,
                               int pointsRedeemed) {
}
