package com.bookworm.bookstore.admin.catalog.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** openapi {@code AuthorRequest}. */
public record AuthorRequest(
        @NotBlank @Size(max = 120) String name,
        @Size(max = 140) @Pattern(regexp = "^[a-z0-9]+(-[a-z0-9]+)*$", message = "must be a lowercase kebab-case slug")
        String slug,
        @Size(max = 4000) String bio,
        @Size(max = 500) String photoUrl) {
}
