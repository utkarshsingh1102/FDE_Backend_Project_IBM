package com.bookworm.bookstore.common.pricing;

import java.math.BigDecimal;

/** {@code reasonCode} is null when valid, else an {@code ErrorCode} name (COUPON_*). */
public record CouponEvaluation(boolean valid, BigDecimal discount, String reasonCode, String message) {
}
