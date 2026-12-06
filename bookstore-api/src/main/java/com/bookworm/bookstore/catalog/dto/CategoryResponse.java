package com.bookworm.bookstore.catalog.dto;

/** openapi {@code Category}. */
public record CategoryResponse(Long id, String name, String slug, String description, Long parentId,
                               boolean showInMenu, int sortOrder, long bookCount) {
}
