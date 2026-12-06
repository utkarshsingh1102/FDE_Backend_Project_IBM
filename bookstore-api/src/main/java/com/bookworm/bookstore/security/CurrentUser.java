package com.bookworm.bookstore.security;

import com.bookworm.bookstore.common.exception.ErrorCode;
import com.bookworm.bookstore.common.exception.UnauthorizedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Optional;

/** The caller, read from the current JWT authentication. JWT {@code sub} = user id. */
@Component
public class CurrentUser {

    /** @throws UnauthorizedException 401 UNAUTHORIZED when the request is anonymous */
    public Long requireUserId() {
        return userId().orElseThrow(() ->
                new UnauthorizedException(ErrorCode.UNAUTHORIZED, "Full authentication is required"));
    }

    /** Present for authenticated requests (use on optional-auth endpoints). */
    public Optional<Long> userId() {
        return jwt().map(Jwt::getSubject).map(Long::valueOf);
    }

    public boolean isAuthenticated() {
        return jwt().isPresent();
    }

    public boolean isAdmin() {
        Authentication auth = authentication();
        return auth != null && auth.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }

    /** The token's {@code jti} (for logout/revocation). */
    public Optional<String> tokenId() {
        return jwt().map(Jwt::getId);
    }

    public Optional<Instant> tokenExpiry() {
        return jwt().map(Jwt::getExpiresAt);
    }

    public Optional<Jwt> jwt() {
        return authentication() instanceof JwtAuthenticationToken token ? Optional.of(token.getToken())
                : Optional.empty();
    }

    private static Authentication authentication() {
        return SecurityContextHolder.getContext().getAuthentication();
    }
}
