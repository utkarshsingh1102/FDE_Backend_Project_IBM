package com.bookworm.bookstore.admin.catalog.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** openapi {@code CategoryRequest}. */
public record CategoryRequest(
        @NotBlank @Size(max = 80) String name,
        @Size(max = 100) @Pattern(regexp = "^[a-z0-9]+(-[a-z0-9]+)*$", message = "must be a lowercase kebab-case slug")
        String slug,
        @Size(max = 500) String description,
        Long parentId,
        Boolean showInMenu,
        Integer sortOrder) {
}
