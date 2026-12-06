package com.bookworm.bookstore.admin.catalog.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** openapi {@code PublisherRequest}. */
public record PublisherRequest(
        @NotBlank @Size(max = 120) String name,
        @Size(max = 140) @Pattern(regexp = "^[a-z0-9]+(-[a-z0-9]+)*$", message = "must be a lowercase kebab-case slug")
        String slug,
        @Size(max = 1000) String description,
        @Size(max = 255) String website,
        @Size(max = 500) String logoUrl) {
}
