package com.bookworm.bookstore.payment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Card details for CREDIT_CARD / DEBIT_CARD. Card number and CVV are never stored or logged. */
public record CardDetailsRequest(
        @NotBlank @Pattern(regexp = "^[0-9]{13,19}$", message = "must be 13-19 digits") String cardNumber,
        @NotBlank @Size(max = 100) String nameOnCard,
        @NotBlank @Pattern(regexp = "^(0[1-9]|1[0-2])/[0-9]{4}$", message = "must be MM/YYYY") String expiry,
        @NotBlank @Pattern(regexp = "^[0-9]{3}$", message = "must be 3 digits") String cvv) {

    @Override
    public String toString() {
        return "CardDetailsRequest[masked]";
    }
}
