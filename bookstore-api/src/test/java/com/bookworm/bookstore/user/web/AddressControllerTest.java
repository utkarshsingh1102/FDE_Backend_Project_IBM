package com.bookworm.bookstore.user.web;

import com.bookworm.bookstore.support.IntegrationTest;
import com.bookworm.bookstore.support.TestUsers;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static com.bookworm.bookstore.support.AuthSupport.bearer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** IT-ADDR-01. */
@IntegrationTest
class AddressControllerTest {

    @Autowired MockMvc mockMvc;

    private static String body(String city, String pincode, boolean makeDefault) {
        return """
                {"firstName":"Riya","lastName":"Sharma","line1":"221 Residency Road","city":"%s","state":"Karnataka",
                 "pincode":"%s","phone":"9876543210","email":"r@example.com","makeDefault":%s}
                """.formatted(city, pincode, makeDefault);
    }

    private long create(String token, String city, boolean makeDefault) throws Exception {
        String json = mockMvc.perform(post("/api/v1/addresses").with(bearer(token))
                        .contentType(MediaType.APPLICATION_JSON).content(body(city, "560025", makeDefault)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(json, "$.id")).longValue();
    }

    @Test
    void firstAddressIsDefaultAndSecondWithMakeDefaultTakesOver() throws Exception {
        TestUsers.RegisteredUser u = TestUsers.register(mockMvc, TestUsers.uniqueEmail());
        mockMvc.perform(post("/api/v1/addresses").with(bearer(u.token())).contentType(MediaType.APPLICATION_JSON)
                        .content(body("Bengaluru", "560025", false)))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.isDefault").value(true))
                .andExpect(jsonPath("$.country").value("India"))
                .andExpect(jsonPath("$.phone").value("+919876543210"));
        long second = create(u.token(), "Mysuru", true);

        mockMvc.perform(get("/api/v1/addresses").with(bearer(u.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(second))
                .andExpect(jsonPath("$[0].isDefault").value(true))
                .andExpect(jsonPath("$[1].isDefault").value(false));
    }

    @Test
    void secondAddressWithoutMakeDefaultStaysNonDefault() throws Exception {
        TestUsers.RegisteredUser u = TestUsers.register(mockMvc, TestUsers.uniqueEmail());
        create(u.token(), "A", false);
        long second = create(u.token(), "B", false);
        mockMvc.perform(get("/api/v1/addresses/" + second).with(bearer(u.token())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.isDefault").value(false));
    }

    @Test
    void invalidPincodeAndPhoneListFields() throws Exception {
        TestUsers.RegisteredUser u = TestUsers.register(mockMvc, TestUsers.uniqueEmail());
        String bad = """
                {"firstName":"R","lastName":"S","line1":"x","city":"c","state":"s","pincode":"012345","phone":"1234567890"}
                """;
        mockMvc.perform(post("/api/v1/addresses").with(bearer(u.token())).contentType(MediaType.APPLICATION_JSON).content(bad))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[?(@.field=='pincode')]").isNotEmpty())
                .andExpect(jsonPath("$.errors[?(@.field=='phone')]").isNotEmpty());
    }

    @Test
    void otherUsersAddressIs404() throws Exception {
        TestUsers.RegisteredUser owner = TestUsers.register(mockMvc, TestUsers.uniqueEmail());
        TestUsers.RegisteredUser other = TestUsers.register(mockMvc, TestUsers.uniqueEmail());
        long id = create(owner.token(), "Bengaluru", false);
        mockMvc.perform(get("/api/v1/addresses/" + id).with(bearer(other.token())))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        mockMvc.perform(put("/api/v1/addresses/" + id).with(bearer(other.token())).contentType(MediaType.APPLICATION_JSON)
                .content(body("X", "560025", false))).andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/v1/addresses/" + id).with(bearer(other.token()))).andExpect(status().isNotFound());
        mockMvc.perform(put("/api/v1/addresses/" + id + "/default").with(bearer(other.token())))
                .andExpect(status().isNotFound());
    }

    @Test
    void deletingDefaultPromotesMostRecentRemaining() throws Exception {
        TestUsers.RegisteredUser u = TestUsers.register(mockMvc, TestUsers.uniqueEmail());
        long first = create(u.token(), "First", false);
        create(u.token(), "Second", false);
        long third = create(u.token(), "Third", false);
        mockMvc.perform(delete("/api/v1/addresses/" + first).with(bearer(u.token()))).andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/addresses").with(bearer(u.token())))
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(third))
                .andExpect(jsonPath("$[0].isDefault").value(true));
    }

    @Test
    void setDefaultSwitchesTheFlag() throws Exception {
        TestUsers.RegisteredUser u = TestUsers.register(mockMvc, TestUsers.uniqueEmail());
        long first = create(u.token(), "First", false);
        long second = create(u.token(), "Second", false);
        mockMvc.perform(put("/api/v1/addresses/" + second + "/default").with(bearer(u.token())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.isDefault").value(true));
        mockMvc.perform(get("/api/v1/addresses/" + first).with(bearer(u.token())))
                .andExpect(jsonPath("$.isDefault").value(false));
    }

    @Test
    void updateReplacesFieldsAndForcesIndia() throws Exception {
        TestUsers.RegisteredUser u = TestUsers.register(mockMvc, TestUsers.uniqueEmail());
        long id = create(u.token(), "Old", false);
        mockMvc.perform(put("/api/v1/addresses/" + id).with(bearer(u.token())).contentType(MediaType.APPLICATION_JSON)
                        .content(body("Pune", "411001", false)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.city").value("Pune"))
                .andExpect(jsonPath("$.pincode").value("411001"))
                .andExpect(jsonPath("$.country").value("India"));
    }

    @Test
    void addressesRequireAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/addresses")).andExpect(status().isUnauthorized());
    }
}
