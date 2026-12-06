package com.bookworm.bookstore.it;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/** JT-11 logout revokes the token; a new login works (FR-02, FR-03). */
@JourneyTest
class LogoutJourneyTest extends JourneySupport {

    @Test
    @DisplayName("JT-11 logout → same token 401 TOKEN_REVOKED everywhere; new login works")
    void logoutRevokesToken() throws Exception {
        Customer c = register();
        get("/cart", c.token()).expect(200);
        assertThat(get("/auth/me", c.token()).expect(200).str("$.email")).isEqualTo(c.email());

        post("/auth/logout", null, c.token()).expect(204);
        get("/cart", c.token()).expectProblem(401, "TOKEN_REVOKED");
        get("/auth/me", c.token()).expectProblem(401, "TOKEN_REVOKED");
        post("/auth/logout", null, c.token()).expectProblem(401, "TOKEN_REVOKED");

        post("/auth/login", """
                {"email":"%s","password":"wrong-Passw0rd"}""".formatted(c.email()), null)
                .expectProblem(401, "INVALID_CREDENTIALS");
        Customer again = login(c.email().toUpperCase(), PASSWORD);
        assertThat(again.id()).isEqualTo(c.id());
        assertThat(again.token()).isNotEqualTo(c.token());
        get("/cart", again.token()).expect(200);
    }

    @Test
    @DisplayName("JT-11b tokens expire after 60 minutes")
    void tokenExpires() throws Exception {
        Customer c = register();
        clock.advance(Duration.ofMinutes(59));
        get("/cart", c.token()).expect(200);
        clock.advance(Duration.ofMinutes(2));
        get("/cart", c.token()).expectProblem(401, "UNAUTHORIZED");
    }
}
