package com.bookworm.bookstore.security;

import com.bookworm.bookstore.user.repository.RevokedTokenRepository;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/** Rejects tokens whose {@code jti} was revoked by logout ({@code revoked_tokens}). */
@Component
public class RevokedTokenValidator implements OAuth2TokenValidator<Jwt> {

    public static final String REVOKED_DESCRIPTION = "Token revoked";

    private final RevokedTokenRepository revokedTokenRepository;

    public RevokedTokenValidator(RevokedTokenRepository revokedTokenRepository) {
        this.revokedTokenRepository = revokedTokenRepository;
    }

    @Override
    public OAuth2TokenValidatorResult validate(Jwt jwt) {
        String jti = jwt.getId();
        if (jti != null && revokedTokenRepository.existsById(jti)) {
            return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", REVOKED_DESCRIPTION, null));
        }
        return OAuth2TokenValidatorResult.success();
    }
}
