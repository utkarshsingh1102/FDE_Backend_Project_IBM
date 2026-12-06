package com.bookworm.bookstore.user.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record AddressRequest(
        @NotBlank(message = "must not be blank") @Size(max = 60, message = "must be at most 60 characters") String firstName,
        @NotBlank(message = "must not be blank") @Size(max = 60, message = "must be at most 60 characters") String lastName,
        @NotBlank(message = "must not be blank") @Size(max = 200, message = "must be at most 200 characters") String line1,
        @Size(max = 200, message = "must be at most 200 characters") String line2,
        @NotBlank(message = "must not be blank") @Size(max = 80, message = "must be at most 80 characters") String city,
        @NotBlank(message = "must not be blank") @Size(max = 80, message = "must be at most 80 characters") String state,
        @NotBlank(message = "must not be blank")
        @Pattern(regexp = "^[1-9][0-9]{5}$", message = "must be a 6-digit Indian PIN code") String pincode,
        @Pattern(regexp = "^India$", message = "must be India") String country,
        @NotBlank(message = "must not be blank")
        @Pattern(regexp = "^[6-9][0-9]{9}$", message = "must be a 10-digit Indian mobile number") String phone,
        @Email(message = "must be a valid email address") @Size(max = 255, message = "must be at most 255 characters") String email,
        Boolean makeDefault) {

    public AddressRequest {
        firstName = trim(firstName);
        lastName = trim(lastName);
        line1 = trim(line1);
        line2 = blankToNull(line2);
        city = trim(city);
        state = trim(state);
        pincode = trim(pincode);
        phone = trim(phone);
        email = blankToNull(email);
    }

    private static String trim(String s) {
        return s == null ? null : s.trim();
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
