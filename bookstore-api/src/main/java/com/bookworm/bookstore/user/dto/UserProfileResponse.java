package com.bookworm.bookstore.user.dto;

import com.bookworm.bookstore.user.domain.Role;
import com.bookworm.bookstore.user.domain.User;

import java.time.Instant;

/** openapi {@code UserProfile}. */
public record UserProfileResponse(Long id, String email, String firstName, String lastName, String phone, Role role,
                                  Instant createdAt) {

    public static UserProfileResponse from(User u) {
        return new UserProfileResponse(u.getId(), u.getEmail(), u.getFirstName(), u.getLastName(),
                formatPhone(u.getPhone()), u.getRole(), u.getCreatedAt());
    }

    /** {@code 9876543210} to {@code +919876543210}. */
    public static String formatPhone(String phone) {
        if (phone == null || phone.isBlank()) {
            return null;
        }
        return phone.startsWith("+") ? phone : "+91" + phone;
    }
}
