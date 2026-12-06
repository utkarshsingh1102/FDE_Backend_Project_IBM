package com.bookworm.bookstore.support;

import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.List;
import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

/**
 * MockMvc authentication without real tokens: {@code mockMvc.perform(get(...).with(asCustomer(userId)))}.
 * The decoder is bypassed (no revocation/expiry checks) — use {@link TestUsers} for real-token flows.
 */
public final class AuthSupport {

    private AuthSupport() {
    }

    public static RequestPostProcessor asCustomer(Long userId) {
        return as(userId, "CUSTOMER");
    }

    public static RequestPostProcessor asAdmin(Long userId) {
        return as(userId, "ADMIN");
    }

    public static RequestPostProcessor as(Long userId, String role) {
        return jwt()
                .jwt(j -> j.subject(String.valueOf(userId))
                        .claim("roles", List.of(role))
                        .claim("email", "user" + userId + "@test.local")
                        .issuer("bookworm-api")
                        .jti(UUID.randomUUID().toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    /** {@code Authorization: Bearer <token>} for real tokens. */
    public static RequestPostProcessor bearer(String token) {
        return request -> {
            request.addHeader("Authorization", "Bearer " + token);
            return request;
        };
    }
}
