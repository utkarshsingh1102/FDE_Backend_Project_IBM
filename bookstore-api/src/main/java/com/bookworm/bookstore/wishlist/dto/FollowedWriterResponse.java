package com.bookworm.bookstore.wishlist.dto;

import com.bookworm.bookstore.catalog.domain.Author;

/** openapi {@code AuthorSummary} (bookCount = books visible to the caller). */
public record FollowedWriterResponse(Long id, String name, String slug, String photoUrl, long bookCount) {

    public static FollowedWriterResponse from(Author a, long bookCount) {
        return new FollowedWriterResponse(a.getId(), a.getName(), a.getSlug(), a.getPhotoUrl(), bookCount);
    }
}
