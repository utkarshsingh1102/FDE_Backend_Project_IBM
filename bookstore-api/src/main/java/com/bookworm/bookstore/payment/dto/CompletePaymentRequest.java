package com.bookworm.bookstore.payment.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;

/** {@code card} for CREDIT_CARD/DEBIT_CARD, {@code upiId} for UPI, nothing for WALLET. */
public record CompletePaymentRequest(
        @Valid CardDetailsRequest card,
        @Pattern(regexp = "^[a-zA-Z0-9._-]{2,256}@[a-zA-Z]{2,64}$", message = "must be a valid UPI id (name@handle)")
        String upiId) {

    public static CompletePaymentRequest empty() {
        return new CompletePaymentRequest(null, null);
    }
}
