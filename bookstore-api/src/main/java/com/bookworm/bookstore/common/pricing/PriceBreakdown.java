package com.bookworm.bookstore.common.pricing;

import java.math.BigDecimal;

/**
 * Result of {@link PricingCalculator#calculate}. All money values are scale 2.
 * {@code maxRedeemablePoints} = min(policy limit on (subtotal − couponDiscount), availablePoints).
 */
public record PriceBreakdown(int itemCount, BigDecimal subtotal, String couponCode, BigDecimal couponDiscount,
                             int pointsRedeemed, BigDecimal pointsDiscount, BigDecimal taxableAmount,
                             BigDecimal taxRatePercent, BigDecimal taxAmount, BigDecimal deliveryCharge,
                             boolean freeDeliveryApplied, BigDecimal amountToFreeDelivery, BigDecimal totalAmount,
                             int pointsToEarn, int maxRedeemablePoints) {
}
