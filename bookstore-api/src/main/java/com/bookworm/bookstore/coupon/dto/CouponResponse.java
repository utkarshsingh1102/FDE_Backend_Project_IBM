package com.bookworm.bookstore.coupon.dto;

import com.bookworm.bookstore.coupon.domain.Coupon;
import com.bookworm.bookstore.coupon.domain.DiscountType;

import java.math.BigDecimal;
import java.time.Instant;

/** openapi {@code Coupon} (admin view). */
public record CouponResponse(Long id, String code, String description, DiscountType discountType,
                             BigDecimal discountValue, BigDecimal maxDiscount, BigDecimal minOrderAmount,
                             Instant validFrom, Instant validTo, Integer usageLimit, Integer perUserLimit,
                             int usedCount, boolean active) {

    public static CouponResponse from(Coupon c) {
        return new CouponResponse(c.getId(), c.getCode(), c.getDescription(), c.getDiscountType(),
                c.getDiscountValue(), c.getMaxDiscount(), c.getMinOrderAmount(), c.getValidFrom(), c.getValidTo(),
                c.getUsageLimit(), c.getPerUserLimit(), c.getUsedCount(), c.isActive());
    }
}
