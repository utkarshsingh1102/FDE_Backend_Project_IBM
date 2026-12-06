package com.bookworm.bookstore.coupon.dto;

import com.bookworm.bookstore.coupon.domain.Coupon;
import com.bookworm.bookstore.coupon.domain.DiscountType;

import java.math.BigDecimal;
import java.time.Instant;

/** openapi {@code CouponPublic}. */
public record CouponPublicResponse(String code, String description, DiscountType discountType,
                                   BigDecimal discountValue, BigDecimal maxDiscount, BigDecimal minOrderAmount,
                                   Instant validTo) {

    public static CouponPublicResponse from(Coupon c) {
        return new CouponPublicResponse(c.getCode(), c.getDescription(), c.getDiscountType(), c.getDiscountValue(),
                c.getMaxDiscount(), c.getMinOrderAmount(), c.getValidTo());
    }
}
