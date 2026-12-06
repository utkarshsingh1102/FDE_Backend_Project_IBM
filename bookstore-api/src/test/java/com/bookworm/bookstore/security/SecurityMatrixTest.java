package com.bookworm.bookstore.security;

import com.bookworm.bookstore.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static com.bookworm.bookstore.support.AuthSupport.asAdmin;
import static com.bookworm.bookstore.support.AuthSupport.asCustomer;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Filter-chain level checks (no feature controllers exist in WP0, so authorised requests end in 404). */
@IntegrationTest
class SecurityMatrixTest {

    @Autowired MockMvc mockMvc;

    @Test
    void healthIsPublic() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void apiDocsArePublic() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("Book Worm e-Bookstore API"))
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"));
    }

    @Test
    void protectedEndpointWithoutTokenIs401Problem() throws Exception {
        mockMvc.perform(get("/api/v1/cart"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.title").value("Unauthorized"))
                .andExpect(jsonPath("$.type").value("https://bookworm.example.com/problems/unauthorized"))
                .andExpect(jsonPath("$.instance").value("/api/v1/cart"))
                .andExpect(jsonPath("$.timestamp").isString());
    }

    @Test
    void malformedAuthorizationHeaderIs401Problem() throws Exception {
        mockMvc.perform(get("/api/v1/cart").header("Authorization", "Bearer not-a-jwt"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void adminEndpointWithCustomerIs403Problem() throws Exception {
        mockMvc.perform(get("/api/v1/admin/stores").with(asCustomer(999L)))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("FORBIDDEN"))
                .andExpect(jsonPath("$.instance").value("/api/v1/admin/stores"));
    }

    @Test
    void adminEndpointWithAdminPassesSecurity() throws Exception {
        mockMvc.perform(get("/api/v1/admin/stores").with(asAdmin(1L)))
                .andExpect(status().isNotFound());
    }

    @Test
    void publicCatalogGetIsNotUnauthorized() throws Exception {
        mockMvc.perform(get("/api/v1/books"))
                .andExpect(status().is(not(401)))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        mockMvc.perform(get("/api/v1/store/policy")).andExpect(status().is(not(401)));
        mockMvc.perform(get("/api/v1/categories")).andExpect(status().is(not(401)));
    }

    @Test
    void corsPreflightForAllowedOrigin() throws Exception {
        mockMvc.perform(options("/api/v1/books")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));
    }
}
