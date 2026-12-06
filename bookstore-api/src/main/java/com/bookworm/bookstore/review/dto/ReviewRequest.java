package com.bookworm.bookstore.review.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** The comment is trimmed; a blank comment becomes {@code null}. */
public record ReviewRequest(
        @NotNull(message = "must not be null") @Min(value = 1, message = "must be between 1 and 5")
        @Max(value = 5, message = "must be between 1 and 5") Integer rating,
        @Size(max = 100, message = "must be at most 100 characters") String comment) {

    public ReviewRequest {
        comment = comment == null || comment.isBlank() ? null : comment.trim();
    }
}
