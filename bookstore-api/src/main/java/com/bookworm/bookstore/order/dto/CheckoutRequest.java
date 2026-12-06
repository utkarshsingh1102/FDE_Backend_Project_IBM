package com.bookworm.bookstore.order.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** openapi {@code CheckoutRequest} (preview and place order). */
public record CheckoutRequest(@NotNull Long addressId, @Size(max = 40) String couponCode, @Min(0) Integer redeemPoints) {

    public int redeemPointsOrZero() {
        return redeemPoints == null ? 0 : redeemPoints;
    }
}
