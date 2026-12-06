package com.bookworm.bookstore.catalog;

import com.bookworm.bookstore.support.AuthSupport;
import com.bookworm.bookstore.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** IT-CAT-05 — /authors and /publishers. */
@IntegrationTest
class AuthorAndPublisherControllerTest {

    @Autowired MockMvc mockMvc;
    @Autowired SeedLookup seed;

    @Test
    void listAndSearchAuthors() throws Exception {
        mockMvc.perform(get("/api/v1/authors"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(21))
                .andExpect(jsonPath("$.content[0].name").value("Ananya Rao"));
        mockMvc.perform(get("/api/v1/authors").param("q", "reed"))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].name").value("Daniel Reed"))
                .andExpect(jsonPath("$.content[0].bookCount").value(2));
    }

    @Test
    void authorDetailShowsFollowersAndFollowedByMe() throws Exception {
        Long reed = seed.authorId("daniel-reed");
        mockMvc.perform(get("/api/v1/authors/{id}", reed))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Daniel Reed"))
                .andExpect(jsonPath("$.bio").exists())
                .andExpect(jsonPath("$.bookCount").value(2))
                .andExpect(jsonPath("$.followerCount", greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.followedByMe").value(false));
        mockMvc.perform(get("/api/v1/authors/{id}", reed).with(AuthSupport.asCustomer(seed.readerId())))
                .andExpect(jsonPath("$.followedByMe").value(true));
        mockMvc.perform(get("/api/v1/authors/999999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void authorBooks() throws Exception {
        Long reed = seed.authorId("daniel-reed");
        mockMvc.perform(get("/api/v1/authors/{id}/books", reed))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content", hasSize(2)));
        // members-only edition is visible only to authenticated callers
        Long arjun = seed.authorId("arjun-patel");
        mockMvc.perform(get("/api/v1/authors/{id}/books", arjun))
                .andExpect(jsonPath("$.totalElements").value(1));
        mockMvc.perform(get("/api/v1/authors/{id}/books", arjun).with(AuthSupport.asCustomer(seed.readerId())))
                .andExpect(jsonPath("$.totalElements").value(2));
        mockMvc.perform(get("/api/v1/authors/999999/books"))
                .andExpect(status().isNotFound());
    }

    @Test
    void publishers() throws Exception {
        mockMvc.perform(get("/api/v1/publishers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(5));
        mockMvc.perform(get("/api/v1/publishers").param("q", "abc"))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].bookCount").value(4));
        Long abc = seed.publisherId("abc-publishers");
        mockMvc.perform(get("/api/v1/publishers/{id}", abc))
                .andExpect(jsonPath("$.name").value("ABC Publishers"))
                .andExpect(jsonPath("$.slug").value("abc-publishers"))
                .andExpect(jsonPath("$.website").exists())
                .andExpect(jsonPath("$.bookCount").value(4));
        mockMvc.perform(get("/api/v1/publishers/{id}/books", abc))
                .andExpect(jsonPath("$.totalElements").value(4));
        mockMvc.perform(get("/api/v1/publishers/{id}/books", abc).with(AuthSupport.asCustomer(seed.readerId())))
                .andExpect(jsonPath("$.totalElements").value(5));
        mockMvc.perform(get("/api/v1/publishers/999999")).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/publishers/999999/books")).andExpect(status().isNotFound());
    }
}
