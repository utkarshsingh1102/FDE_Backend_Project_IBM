package com.bookworm.bookstore.security;

import org.springframework.boot.context.properties.bind.DefaultValue;

/** {@code bookworm.security.jwt.*}: HMAC secret (≥ 32 bytes), issuer, token lifetime. */
public record JwtProperties(String secret,
                            @DefaultValue("bookworm-api") String issuer,
                            @DefaultValue("60") int expiryMinutes) {
}
