package com.bookworm.bookstore.user.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank(message = "must not be blank") @Email(message = "must be a valid email address")
        @Size(max = 255, message = "must be at most 255 characters") String email,
        @NotBlank(message = "must not be blank")
        @Size(min = 8, max = 64, message = "must be 8 to 64 characters")
        @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).*$", message = "must contain at least one letter and one digit")
        String password,
        @NotBlank(message = "must not be blank") @Size(max = 60, message = "must be at most 60 characters") String firstName,
        @NotBlank(message = "must not be blank") @Size(max = 60, message = "must be at most 60 characters") String lastName,
        @Pattern(regexp = "^[6-9][0-9]{9}$", message = "must be a 10-digit Indian mobile number") String phone) {

    public RegisterRequest {
        email = email == null ? null : email.trim();
        firstName = firstName == null ? null : firstName.trim();
        lastName = lastName == null ? null : lastName.trim();
        phone = phone == null || phone.isBlank() ? null : phone.trim();
    }
}
