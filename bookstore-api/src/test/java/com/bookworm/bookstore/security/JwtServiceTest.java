package com.bookworm.bookstore.security;

import com.bookworm.bookstore.support.IntegrationTest;
import com.bookworm.bookstore.support.MutableClock;
import com.bookworm.bookstore.support.SeedData;
import com.bookworm.bookstore.user.domain.RevokedToken;
import com.bookworm.bookstore.user.domain.User;
import com.bookworm.bookstore.user.repository.RevokedTokenRepository;
import com.bookworm.bookstore.user.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidationException;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Duration;
import java.time.Instant;

import static com.bookworm.bookstore.support.AuthSupport.bearer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class JwtServiceTest {

    @Autowired JwtService jwtService;
    @Autowired JwtDecoder jwtDecoder;
    @Autowired UserRepository userRepository;
    @Autowired RevokedTokenRepository revokedTokenRepository;
    @Autowired MutableClock clock;
    @Autowired MockMvc mockMvc;

    @AfterEach
    void resetClock() {
        clock.reset();
    }

    private User reader() {
        return userRepository.findByEmailIgnoreCase(SeedData.READER_EMAIL).orElseThrow();
    }

    @Test
    void issuedTokenDecodesWithExpectedClaims() {
        User reader = reader();
        IssuedToken issued = jwtService.issue(reader);

        assertThat(issued.expiresInSeconds()).isEqualTo(3600);
        assertThat(issued.expiresAt()).isEqualTo(MutableClock.BASE.plus(Duration.ofMinutes(60)));

        Jwt jwt = jwtDecoder.decode(issued.token());
        assertThat(jwt.getSubject()).isEqualTo(String.valueOf(reader.getId()));
        assertThat(jwt.getClaimAsString("iss")).isEqualTo("bookworm-api");
        assertThat(jwt.getClaimAsString("email")).isEqualTo(SeedData.READER_EMAIL);
        assertThat(jwt.getClaimAsStringList("roles")).containsExactly("CUSTOMER");
        assertThat(jwt.getId()).isEqualTo(issued.jti());
        assertThat(jwt.getIssuedAt()).isEqualTo(MutableClock.BASE);
        assertThat(jwt.getHeaders()).containsEntry("alg", "HS256");
    }

    @Test
    void revokedTokenIsRejected() throws Exception {
        User reader = reader();
        IssuedToken issued = jwtService.issue(reader);
        RevokedToken revoked = new RevokedToken();
        revoked.setJti(issued.jti());
        revoked.setUserId(reader.getId());
        revoked.setExpiresAt(issued.expiresAt());
        revokedTokenRepository.save(revoked);

        assertThatThrownBy(() -> jwtDecoder.decode(issued.token())).isInstanceOf(JwtValidationException.class);

        mockMvc.perform(get("/api/v1/cart").with(bearer(issued.token())))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("TOKEN_REVOKED"));
    }

    @Test
    void tamperedTokenIsRejected() {
        String token = jwtService.issue(reader()).token();
        String tampered = token.substring(0, token.length() - 2) + (token.endsWith("AA") ? "BB" : "AA");
        assertThatThrownBy(() -> jwtDecoder.decode(tampered)).isInstanceOf(BadJwtException.class);
    }

    @Test
    void expiryFollowsTheApplicationClock() throws Exception {
        String token = jwtService.issue(reader()).token();
        // valid now: passes the filter chain (no controller yet → 404, but not 401)
        mockMvc.perform(get("/api/v1/cart").with(bearer(token)))
                .andExpect(status().isNotFound());

        clock.advance(Duration.ofMinutes(61));
        mockMvc.perform(get("/api/v1/cart").with(bearer(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        assertThat(Instant.now(clock)).isAfter(MutableClock.BASE);
    }
}
