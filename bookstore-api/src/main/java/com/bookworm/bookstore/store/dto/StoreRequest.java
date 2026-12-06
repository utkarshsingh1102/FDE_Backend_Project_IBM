package com.bookworm.bookstore.store.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** openapi {@code StoreRequest}. */
public record StoreRequest(
        @NotBlank @Pattern(regexp = "^[A-Z0-9-]{2,30}$", message = "must be 2-30 characters of A-Z, 0-9 or '-'")
        String code,
        @NotBlank @Size(max = 120) String name,
        @Size(max = 500) String description,
        Boolean active,
        Boolean makeDefault) {
}
