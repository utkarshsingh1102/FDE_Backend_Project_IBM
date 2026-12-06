package com.bookworm.bookstore.user.web;

import com.bookworm.bookstore.support.IntegrationTest;
import com.bookworm.bookstore.support.SeedData;
import com.bookworm.bookstore.support.TestUsers;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static com.bookworm.bookstore.support.AuthSupport.bearer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** IT-AUTH-01. */
@IntegrationTest
class AuthControllerTest {

    @Autowired MockMvc mockMvc;

    private static String registerBody(String email, String password) {
        return """
                {"email":"%s","password":"%s","firstName":"Neha","lastName":"Gupta","phone":"9123456780"}
                """.formatted(email, password);
    }

    @Test
    void registerReturns201WithTokenAndCustomerRole() throws Exception {
        String email = TestUsers.uniqueEmail();
        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody("  " + email.toUpperCase() + " ", "Secret123")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accessToken").isString())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(3600))
                .andExpect(jsonPath("$.user.role").value("CUSTOMER"))
                .andExpect(jsonPath("$.user.email").value(email))
                .andExpect(jsonPath("$.user.phone").value("+919123456780"))
                .andExpect(jsonPath("$.user.passwordHash").doesNotExist());
    }

    @Test
    void duplicateEmailIsCaseInsensitiveConflict() throws Exception {
        String email = TestUsers.uniqueEmail();
        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(registerBody(email, "Secret123"))).andExpect(status().isCreated());
        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody(email.toUpperCase(), "Secret123")))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("EMAIL_ALREADY_REGISTERED"));
    }

    @Test
    void weakPasswordListsPasswordField() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody(TestUsers.uniqueEmail(), "abcdefgh")))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[?(@.field=='password')]").isNotEmpty());
    }

    @Test
    void invalidPhoneIsRejected() throws Exception {
        String body = """
                {"email":"%s","password":"Secret123","firstName":"A","lastName":"B","phone":"1234567890"}
                """.formatted(TestUsers.uniqueEmail());
        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[?(@.field=='phone')]").isNotEmpty());
    }

    @Test
    void seedReaderCanLogIn() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"%s\"}"
                                .formatted(SeedData.READER_EMAIL, SeedData.READER_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.firstName").value("Riya"))
                .andExpect(jsonPath("$.user.phone").value("+919876543210"))
                .andExpect(jsonPath("$.user.role").value("CUSTOMER"));
    }

    @Test
    void wrongPasswordAndUnknownEmailGiveSameInvalidCredentials() throws Exception {
        for (String email : new String[] {SeedData.READER_EMAIL, "nobody-" + TestUsers.uniqueEmail()}) {
            mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"%s\",\"password\":\"Wrong123\"}".formatted(email)))
                    .andExpect(status().isUnauthorized())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
                    .andExpect(jsonPath("$.detail").value("Invalid email or password"));
        }
    }

    @Test
    void meWithRealTokenThenLogoutRevokesIt() throws Exception {
        TestUsers.RegisteredUser user = TestUsers.register(mockMvc, TestUsers.uniqueEmail());
        mockMvc.perform(get("/api/v1/auth/me").with(bearer(user.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(user.userId()))
                .andExpect(jsonPath("$.email").value(user.email()));

        mockMvc.perform(post("/api/v1/auth/logout").with(bearer(user.token()))).andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/auth/me").with(bearer(user.token())))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("TOKEN_REVOKED"));
    }

    @Test
    void logoutWithoutTokenIs401() throws Exception {
        mockMvc.perform(post("/api/v1/auth/logout"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void updateMeChangesNamesAndPhone() throws Exception {
        TestUsers.RegisteredUser user = TestUsers.register(mockMvc, TestUsers.uniqueEmail());
        mockMvc.perform(put("/api/v1/auth/me").with(bearer(user.token())).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"Anita\",\"lastName\":\"Rao\",\"phone\":\"9988776655\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.firstName").value("Anita"))
                .andExpect(jsonPath("$.phone").value("+919988776655"));
        mockMvc.perform(get("/api/v1/auth/me").with(bearer(user.token())))
                .andExpect(jsonPath("$.lastName").value("Rao"))
                .andExpect(jsonPath("$.phone").value("+919988776655"));
    }

    @Test
    void updateMeValidatesNames() throws Exception {
        TestUsers.RegisteredUser user = TestUsers.register(mockMvc, TestUsers.uniqueEmail());
        mockMvc.perform(put("/api/v1/auth/me").with(bearer(user.token())).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"\",\"lastName\":\"Rao\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[?(@.field=='firstName')]").isNotEmpty());
    }

    @Test
    void registeredUserCanLogInWithTrimmedMixedCaseEmail() throws Exception {
        String email = TestUsers.uniqueEmail();
        TestUsers.register(mockMvc, email);
        String body = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\" %s \",\"password\":\"%s\"}".formatted(email.toUpperCase(), TestUsers.DEFAULT_PASSWORD)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        org.assertj.core.api.Assertions.assertThat((String) JsonPath.read(body, "$.user.email")).isEqualTo(email);
    }
}
