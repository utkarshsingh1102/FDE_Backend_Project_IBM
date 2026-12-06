package com.bookworm.bookstore.user.dto;

import jakarta.validation.constraints.NotBlank;

public record LoginRequest(@NotBlank(message = "must not be blank") String email,
                           @NotBlank(message = "must not be blank") String password) {
}
