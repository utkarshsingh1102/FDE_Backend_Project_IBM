package com.bookworm.bookstore.wishlist.dto;

import jakarta.validation.constraints.NotNull;

public record WishlistAddRequest(@NotNull(message = "must not be null") Long bookId) {
}
