package com.bookworm.bookstore.coupon.dto;

import com.bookworm.bookstore.coupon.domain.DiscountType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * openapi {@code CouponRequest}. The code is upper-cased by the service (lower-case input is accepted).
 * Cross-field rules (validTo after validFrom, PERCENT ≤ 100) are checked by the service → 400.
 */
public record CouponRequest(
        @NotBlank @Pattern(regexp = "^[A-Za-z0-9]{4,40}$", message = "must be 4-40 letters or digits") String code,
        @NotBlank @Size(max = 255) String description,
        @NotNull DiscountType discountType,
        @NotNull @DecimalMin("0.01") BigDecimal discountValue,
        @DecimalMin("0") BigDecimal maxDiscount,
        @DecimalMin("0") BigDecimal minOrderAmount,
        @NotNull Instant validFrom,
        @NotNull Instant validTo,
        @Min(1) Integer usageLimit,
        @Min(1) Integer perUserLimit,
        Boolean active) {
}
