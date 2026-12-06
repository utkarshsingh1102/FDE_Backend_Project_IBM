package com.bookworm.bookstore.coupon.dto;

import java.math.BigDecimal;

/** openapi {@code CouponValidation}; {@code reasonCode} is null when valid. */
public record CouponValidationResponse(String code, boolean valid, BigDecimal discountAmount, BigDecimal cartSubtotal,
                                       String message, String reasonCode) {
}
