package com.bookworm.bookstore.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UpdateProfileRequest(
        @NotBlank(message = "must not be blank") @Size(max = 60, message = "must be at most 60 characters") String firstName,
        @NotBlank(message = "must not be blank") @Size(max = 60, message = "must be at most 60 characters") String lastName,
        @Pattern(regexp = "^[6-9][0-9]{9}$", message = "must be a 10-digit Indian mobile number") String phone) {

    public UpdateProfileRequest {
        firstName = firstName == null ? null : firstName.trim();
        lastName = lastName == null ? null : lastName.trim();
        phone = phone == null || phone.isBlank() ? null : phone.trim();
    }
}
