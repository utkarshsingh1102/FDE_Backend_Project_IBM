package com.bookworm.bookstore.security;

import java.time.Instant;

/** A freshly signed access token. */
public record IssuedToken(String token, String jti, Instant expiresAt, long expiresInSeconds) {
}
