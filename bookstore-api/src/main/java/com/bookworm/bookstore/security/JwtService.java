package com.bookworm.bookstore.security;

import com.bookworm.bookstore.config.BookwormProperties;
import com.bookworm.bookstore.user.domain.User;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

/** Issues HS256 access tokens: iss, sub (user id), email, roles ["CUSTOMER"|"ADMIN"], jti, iat, exp. */
@Component
public class JwtService {

    public static final String CLAIM_EMAIL = "email";
    public static final String CLAIM_ROLES = "roles";

    private final JwtEncoder jwtEncoder;
    private final Clock clock;
    private final JwtProperties jwt;

    public JwtService(JwtEncoder jwtEncoder, Clock clock, BookwormProperties properties) {
        this.jwtEncoder = jwtEncoder;
        this.clock = clock;
        this.jwt = properties.security().jwt();
    }

    public IssuedToken issue(User user) {
        Instant now = Instant.now(clock).truncatedTo(ChronoUnit.SECONDS);
        Instant expiresAt = now.plus(jwt.expiryMinutes(), ChronoUnit.MINUTES);
        String jti = UUID.randomUUID().toString();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(jwt.issuer())
                .subject(String.valueOf(user.getId()))
                .claim(CLAIM_EMAIL, user.getEmail())
                .claim(CLAIM_ROLES, List.of(user.getRole().name()))
                .id(jti)
                .issuedAt(now)
                .expiresAt(expiresAt)
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new IssuedToken(token, jti, expiresAt, jwt.expiryMinutes() * 60L);
    }
}
