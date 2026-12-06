package com.bookworm.bookstore.store.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.math.BigDecimal;

/** openapi {@code StorePolicyRequest} (full replacement of the policy). */
public record StorePolicyRequest(
        @NotNull @Min(0) @Max(720) Integer cancellationWindowHours,
        @NotNull @Min(0) @Max(90) Integer returnWindowDays,
        @NotNull @DecimalMin("0") BigDecimal freeDeliveryThreshold,
        @NotNull @DecimalMin("0") @DecimalMax("100") BigDecimal taxRatePercent,
        @NotNull @DecimalMin("0") BigDecimal localDeliveryCharge,
        @NotNull @DecimalMin("0") BigDecimal regionalDeliveryCharge,
        @NotNull @DecimalMin("0") BigDecimal nationalDeliveryCharge,
        @NotBlank @Pattern(regexp = "^[1-9][0-9]{5}$", message = "must be a 6-digit PIN code") String warehousePincode,
        @NotNull @Min(0) @Max(100) Integer pointsEarnPer100,
        @NotNull @DecimalMin("0") BigDecimal pointValue,
        @NotNull @Min(0) @Max(100) Integer maxPointsRedeemPercent,
        @NotNull @Min(0) Integer welcomeBonusPoints,
        @NotNull @Min(1) @Max(100) Integer maxQtyPerItem) {
}
