package com.bookworm.bookstore.wallet.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record TopUpRequest(
        @NotNull
        @DecimalMin(value = "1.00", message = "must be at least 1.00")
        @DecimalMax(value = "50000.00", message = "must be at most 50000.00")
        @Digits(integer = 5, fraction = 2, message = "must have at most 2 decimals")
        BigDecimal amount) {
}
