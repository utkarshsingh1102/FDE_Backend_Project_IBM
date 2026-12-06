package com.bookworm.bookstore.wishlist.dto;

import com.bookworm.bookstore.common.dto.BookSummaryResponse;

import java.time.Instant;

/** openapi {@code WishlistItem}. */
public record WishlistItemResponse(Long bookId, BookSummaryResponse book, Instant addedAt) {
}
