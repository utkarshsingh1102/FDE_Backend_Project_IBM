package com.bookworm.bookstore.common.dto;

import com.bookworm.bookstore.common.pricing.PriceBreakdown;

import java.math.BigDecimal;

/** openapi {@code PriceSummary} — the single JSON shape used by cart, checkout preview and orders. */
public record PriceSummaryResponse(int itemCount, BigDecimal subtotal, String couponCode, BigDecimal couponDiscount,
                                   int pointsRedeemed, BigDecimal pointsDiscount, BigDecimal taxableAmount,
                                   BigDecimal taxRatePercent, BigDecimal taxAmount, BigDecimal deliveryCharge,
                                   boolean freeDeliveryApplied, BigDecimal amountToFreeDelivery,
                                   BigDecimal totalAmount, int pointsToEarn) {

    public static PriceSummaryResponse from(PriceBreakdown b) {
        return new PriceSummaryResponse(b.itemCount(), b.subtotal(), b.couponCode(), b.couponDiscount(),
                b.pointsRedeemed(), b.pointsDiscount(), b.taxableAmount(), b.taxRatePercent(), b.taxAmount(),
                b.deliveryCharge(), b.freeDeliveryApplied(), b.amountToFreeDelivery(), b.totalAmount(),
                b.pointsToEarn());
    }
}
