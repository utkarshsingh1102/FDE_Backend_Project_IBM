package com.bookworm.bookstore.common.pricing;

import com.bookworm.bookstore.store.domain.StorePolicy;

import java.math.BigDecimal;

/** Immutable copy of the default store's policy (safe to use outside a transaction). */
public record StorePolicySnapshot(Long storeId, int cancellationWindowHours, int returnWindowDays,
                                  BigDecimal freeDeliveryThreshold, BigDecimal taxRatePercent,
                                  BigDecimal localDeliveryCharge, BigDecimal regionalDeliveryCharge,
                                  BigDecimal nationalDeliveryCharge, String warehousePincode,
                                  int pointsEarnPer100, BigDecimal pointValue, int maxPointsRedeemPercent,
                                  int welcomeBonusPoints, int maxQtyPerItem) {

    public static StorePolicySnapshot from(StorePolicy p) {
        return new StorePolicySnapshot(p.getStore().getId(), p.getCancellationWindowHours(), p.getReturnWindowDays(),
                p.getFreeDeliveryThreshold(), p.getTaxRatePercent(), p.getLocalDeliveryCharge(),
                p.getRegionalDeliveryCharge(), p.getNationalDeliveryCharge(), p.getWarehousePincode(),
                p.getPointsEarnPer100(), p.getPointValue(), p.getMaxPointsRedeemPercent(), p.getWelcomeBonusPoints(),
                p.getMaxQtyPerItem());
    }
}
