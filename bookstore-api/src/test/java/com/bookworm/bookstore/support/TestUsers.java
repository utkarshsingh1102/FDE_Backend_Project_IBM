package com.bookworm.bookstore.support;

import com.jayway.jsonpath.JsonPath;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * Real-token helpers that go through the WP1 auth endpoints ({@code /api/v1/auth/register|login}).
 * They only work once WP1's AuthController exists (full build / WP1 / WP-Test).
 */
public final class TestUsers {

    public static final String DEFAULT_PASSWORD = "Passw0rd1";

    private TestUsers() {
    }

    public record RegisteredUser(Long userId, String token, String email) {
    }

    public static String uniqueEmail() {
        return "it-" + UUID.randomUUID() + "@example.com";
    }

    public static RegisteredUser register(MockMvc mockMvc, String email) throws Exception {
        String body = """
                {"email":"%s","password":"%s","firstName":"Test","lastName":"User"}
                """.formatted(email, DEFAULT_PASSWORD);
        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andReturn();
        return parse(result, email, 201);
    }

    public static RegisteredUser login(MockMvc mockMvc, String email, String password) throws Exception {
        String body = """
                {"email":"%s","password":"%s"}
                """.formatted(email, password);
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andReturn();
        return parse(result, email, 200);
    }

    private static RegisteredUser parse(MvcResult result, String email, int expectedStatus) throws Exception {
        int status = result.getResponse().getStatus();
        String json = result.getResponse().getContentAsString();
        if (status != expectedStatus) {
            throw new IllegalStateException("Auth call for " + email + " returned " + status + ": " + json);
        }
        Number id = JsonPath.read(json, "$.user.id");
        String token = JsonPath.read(json, "$.accessToken");
        return new RegisteredUser(id.longValue(), token, email);
    }
}
