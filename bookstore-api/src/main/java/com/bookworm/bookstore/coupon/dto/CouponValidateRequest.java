package com.bookworm.bookstore.coupon.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** openapi {@code CouponValidateRequest}. */
public record CouponValidateRequest(@NotBlank @Size(max = 40) String code) {
}
