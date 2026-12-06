package com.bookworm.bookstore.store.dto;

import com.bookworm.bookstore.store.domain.CatalogVisibility;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** openapi {@code CatalogRequest}. */
public record CatalogRequest(
        @NotBlank @Size(max = 120) String name,
        @Size(max = 140) @Pattern(regexp = "^[a-z0-9]+(-[a-z0-9]+)*$", message = "must be a lowercase kebab-case slug")
        String slug,
        @Size(max = 500) String description,
        @NotNull CatalogVisibility visibility,
        Boolean active) {
}
