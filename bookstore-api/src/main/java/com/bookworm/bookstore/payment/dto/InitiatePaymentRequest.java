package com.bookworm.bookstore.payment.dto;

import com.bookworm.bookstore.payment.domain.PaymentMethod;
import jakarta.validation.constraints.NotNull;

public record InitiatePaymentRequest(@NotNull Long orderId, @NotNull PaymentMethod method) {
}
