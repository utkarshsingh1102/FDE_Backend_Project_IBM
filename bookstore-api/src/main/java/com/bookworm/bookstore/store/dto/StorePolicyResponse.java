package com.bookworm.bookstore.store.dto;

import com.bookworm.bookstore.store.domain.StorePolicy;

import java.math.BigDecimal;
import java.time.Instant;

/** openapi {@code StorePolicy}. */
public record StorePolicyResponse(Long storeId, int cancellationWindowHours, int returnWindowDays,
                                  BigDecimal freeDeliveryThreshold, BigDecimal taxRatePercent,
                                  BigDecimal localDeliveryCharge, BigDecimal regionalDeliveryCharge,
                                  BigDecimal nationalDeliveryCharge, String warehousePincode, int pointsEarnPer100,
                                  BigDecimal pointValue, int maxPointsRedeemPercent, int welcomeBonusPoints,
                                  int maxQtyPerItem, Instant updatedAt) {

    public static StorePolicyResponse from(StorePolicy p) {
        return new StorePolicyResponse(p.getStore().getId(), p.getCancellationWindowHours(), p.getReturnWindowDays(),
                p.getFreeDeliveryThreshold(), p.getTaxRatePercent(), p.getLocalDeliveryCharge(),
                p.getRegionalDeliveryCharge(), p.getNationalDeliveryCharge(), p.getWarehousePincode(),
                p.getPointsEarnPer100(), p.getPointValue(), p.getMaxPointsRedeemPercent(), p.getWelcomeBonusPoints(),
                p.getMaxQtyPerItem(), p.getUpdatedAt());
    }
}
