package com.bookworm.bookstore.order.dto;

import jakarta.validation.constraints.NotNull;

/** openapi {@code ChangeOrderAddressRequest}. */
public record ChangeOrderAddressRequest(@NotNull Long addressId) {
}
