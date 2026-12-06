package com.bookworm.bookstore.user.dto;

import com.bookworm.bookstore.user.domain.Address;

import java.time.Instant;

/** openapi {@code Address}. */
public record AddressResponse(Long id, String firstName, String lastName, String line1, String line2, String city,
                              String state, String pincode, String country, String phone, String email,
                              boolean isDefault, Instant createdAt, Instant updatedAt) {

    public static AddressResponse from(Address a) {
        return new AddressResponse(a.getId(), a.getFirstName(), a.getLastName(), a.getLine1(), a.getLine2(),
                a.getCity(), a.getState(), a.getPincode(), a.getCountry(),
                UserProfileResponse.formatPhone(a.getPhone()), a.getEmail(), a.isDefault(), a.getCreatedAt(),
                a.getUpdatedAt());
    }
}
