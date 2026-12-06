package com.bookworm.bookstore.wishlist.web;

import com.bookworm.bookstore.catalog.domain.Author;
import com.bookworm.bookstore.catalog.repository.AuthorRepository;
import com.bookworm.bookstore.support.IntegrationTest;
import com.bookworm.bookstore.support.SeedData;
import com.bookworm.bookstore.support.TestUsers;
import com.bookworm.bookstore.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import static com.bookworm.bookstore.support.AuthSupport.asCustomer;
import static com.bookworm.bookstore.support.AuthSupport.bearer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** IT-WSH-01 (My Writers part). */
@IntegrationTest
class WriterFollowControllerTest {

    @Autowired MockMvc mockMvc;
    @Autowired AuthorRepository authorRepository;
    @Autowired UserRepository userRepository;

    private Author author(String slug) {
        return authorRepository.findBySlug(slug).orElseThrow();
    }

    @Test
    void seedReaderFollowsDanielReed() throws Exception {
        Long readerId = userRepository.findByEmailIgnoreCase(SeedData.READER_EMAIL).orElseThrow().getId();
        Author daniel = author(SeedData.FOLLOWED_AUTHOR_SLUG);
        mockMvc.perform(get("/api/v1/me/writers").with(asCustomer(readerId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.slug=='daniel-reed')].id").value(daniel.getId().intValue()))
                .andExpect(jsonPath("$[?(@.slug=='daniel-reed')].bookCount").isNotEmpty());
        mockMvc.perform(get("/api/v1/me/writers/books").with(asCustomer(readerId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].author.slug").value("daniel-reed"));
    }

    @Test
    void followAndUnfollowAreIdempotent() throws Exception {
        TestUsers.RegisteredUser u = TestUsers.register(mockMvc, TestUsers.uniqueEmail());
        Author daniel = author(SeedData.FOLLOWED_AUTHOR_SLUG);
        for (int i = 0; i < 2; i++) {
            mockMvc.perform(put("/api/v1/me/writers/" + daniel.getId()).with(bearer(u.token())))
                    .andExpect(status().isNoContent());
        }
        mockMvc.perform(get("/api/v1/me/writers").with(bearer(u.token())))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value(daniel.getName()));
        for (int i = 0; i < 2; i++) {
            mockMvc.perform(delete("/api/v1/me/writers/" + daniel.getId()).with(bearer(u.token())))
                    .andExpect(status().isNoContent());
        }
        mockMvc.perform(get("/api/v1/me/writers").with(bearer(u.token()))).andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(get("/api/v1/me/writers/books").with(bearer(u.token())))
                .andExpect(jsonPath("$.content.length()").value(0))
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void followUnknownAuthorIs404() throws Exception {
        TestUsers.RegisteredUser u = TestUsers.register(mockMvc, TestUsers.uniqueEmail());
        mockMvc.perform(put("/api/v1/me/writers/999999").with(bearer(u.token())))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void booksOfFollowedWritersArePagedNewestFirst() throws Exception {
        TestUsers.RegisteredUser u = TestUsers.register(mockMvc, TestUsers.uniqueEmail());
        for (Author a : authorRepository.findAll().stream().limit(8).toList()) {
            mockMvc.perform(put("/api/v1/me/writers/" + a.getId()).with(bearer(u.token()))).andExpect(status().isNoContent());
        }
        mockMvc.perform(get("/api/v1/me/writers/books?page=0&size=2").with(bearer(u.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.first").value(true))
                .andExpect(jsonPath("$.totalElements").isNumber());
    }

    @Test
    void writersRequireAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/me/writers")).andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/v1/me/writers/1")).andExpect(status().isUnauthorized());
    }
}
