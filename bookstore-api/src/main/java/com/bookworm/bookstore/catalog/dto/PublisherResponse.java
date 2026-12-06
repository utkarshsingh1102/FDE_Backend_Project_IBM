package com.bookworm.bookstore.catalog.dto;

/** openapi {@code Publisher}. */
public record PublisherResponse(Long id, String name, String slug, String description, String website,
                                String logoUrl, long bookCount) {
}
