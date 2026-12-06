package com.bookworm.bookstore.catalog.dto;

/** openapi {@code AuthorDetail} (AuthorSummary fields + bio, followerCount, followedByMe; flat). */
public record AuthorDetailResponse(Long id, String name, String slug, String photoUrl, long bookCount, String bio,
                                   long followerCount, boolean followedByMe) {
}
