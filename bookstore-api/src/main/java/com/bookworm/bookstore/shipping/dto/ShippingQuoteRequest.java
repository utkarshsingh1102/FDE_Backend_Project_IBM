package com.bookworm.bookstore.shipping.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.util.List;

/** {@code items} omitted → quote the authenticated caller's cart. */
public record ShippingQuoteRequest(
        @NotBlank @Pattern(regexp = "^[1-9][0-9]{5}$", message = "must be a 6-digit Indian PIN code") String pincode,
        List<@Valid @NotNull Item> items) {

    public record Item(@NotNull Long bookId, @NotNull @Min(1) @Max(10) Integer quantity) {
    }
}
