package com.bookworm.bookstore.review.dto;

import com.bookworm.bookstore.review.domain.Review;
import com.bookworm.bookstore.user.domain.User;

import java.time.Instant;

/** openapi {@code Review}. Needs the lazy {@code user}, so build it inside a transaction. */
public record ReviewResponse(Long id, Long bookId, String reviewerName, int rating, String comment,
                             boolean verifiedPurchase, boolean mine, Instant createdAt, Instant updatedAt) {

    public static ReviewResponse from(Review r, Long callerId) {
        User u = r.getUser();
        return new ReviewResponse(r.getId(), r.getBook().getId(), reviewerName(u), r.getRating(), r.getText(),
                r.isVerifiedPurchase(), callerId != null && callerId.equals(u.getId()), r.getCreatedAt(),
                r.getUpdatedAt());
    }

    /** {@code FirstName L.} */
    static String reviewerName(User u) {
        String first = u.getFirstName() == null ? "" : u.getFirstName().trim();
        String last = u.getLastName() == null ? "" : u.getLastName().trim();
        if (last.isEmpty()) {
            return first;
        }
        return first + " " + last.substring(0, 1).toUpperCase() + ".";
    }
}
