package com.bookworm.bookstore.catalog.dto;

/** openapi {@code AuthorSummary}. */
public record AuthorSummaryResponse(Long id, String name, String slug, String photoUrl, long bookCount) {
}
