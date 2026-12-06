package com.bookworm.bookstore.wishlist.web;

import com.bookworm.bookstore.catalog.domain.Book;
import com.bookworm.bookstore.catalog.repository.BookRepository;
import com.bookworm.bookstore.support.IntegrationTest;
import com.bookworm.bookstore.support.SeedData;
import com.bookworm.bookstore.support.TestUsers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static com.bookworm.bookstore.support.AuthSupport.bearer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** IT-WSH-01 (wishlist part). */
@IntegrationTest
class WishlistControllerTest {

    @Autowired MockMvc mockMvc;
    @Autowired BookRepository bookRepository;

    private Book book(String slug) {
        return bookRepository.findAll().stream().filter(b -> slug.equals(b.getSlug())).findFirst().orElseThrow();
    }

    private static String add(Long bookId) {
        return "{\"bookId\":%d}".formatted(bookId);
    }

    @Test
    void addIs201ThenIdempotent200AndListContainsSummary() throws Exception {
        Book b = book(SeedData.ART_OF_FOCUS_SLUG);
        TestUsers.RegisteredUser u = TestUsers.register(mockMvc, TestUsers.uniqueEmail());
        mockMvc.perform(post("/api/v1/wishlist").with(bearer(u.token())).contentType(MediaType.APPLICATION_JSON)
                        .content(add(b.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.bookId").value(b.getId()))
                .andExpect(jsonPath("$.book.title").value(b.getTitle()))
                .andExpect(jsonPath("$.addedAt").isString());
        mockMvc.perform(post("/api/v1/wishlist").with(bearer(u.token())).contentType(MediaType.APPLICATION_JSON)
                        .content(add(b.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookId").value(b.getId()));
        mockMvc.perform(get("/api/v1/wishlist").with(bearer(u.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].book.author.name").isString())
                .andExpect(jsonPath("$[0].book.price").isNumber());
    }

    @Test
    void listIsNewestFirst() throws Exception {
        Book a = book(SeedData.ART_OF_FOCUS_SLUG);
        Book b = book(SeedData.JOY_OF_MINIMALISM_SLUG);
        TestUsers.RegisteredUser u = TestUsers.register(mockMvc, TestUsers.uniqueEmail());
        mockMvc.perform(post("/api/v1/wishlist").with(bearer(u.token())).contentType(MediaType.APPLICATION_JSON).content(add(a.getId())));
        Thread.sleep(5);
        mockMvc.perform(post("/api/v1/wishlist").with(bearer(u.token())).contentType(MediaType.APPLICATION_JSON).content(add(b.getId())));
        mockMvc.perform(get("/api/v1/wishlist").with(bearer(u.token())))
                .andExpect(jsonPath("$[0].bookId").value(b.getId()))
                .andExpect(jsonPath("$[1].bookId").value(a.getId()));
    }

    @Test
    void removeIsIdempotent204() throws Exception {
        Book b = book(SeedData.ART_OF_FOCUS_SLUG);
        TestUsers.RegisteredUser u = TestUsers.register(mockMvc, TestUsers.uniqueEmail());
        mockMvc.perform(post("/api/v1/wishlist").with(bearer(u.token())).contentType(MediaType.APPLICATION_JSON).content(add(b.getId())));
        mockMvc.perform(delete("/api/v1/wishlist/" + b.getId()).with(bearer(u.token()))).andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/v1/wishlist/" + b.getId()).with(bearer(u.token()))).andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/wishlist").with(bearer(u.token()))).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void membersOnlyBookCanBeAddedByCustomer() throws Exception {
        Book members = book(SeedData.ART_OF_FOCUS_COLLECTORS_SLUG);
        TestUsers.RegisteredUser u = TestUsers.register(mockMvc, TestUsers.uniqueEmail());
        mockMvc.perform(post("/api/v1/wishlist").with(bearer(u.token())).contentType(MediaType.APPLICATION_JSON)
                        .content(add(members.getId())))
                .andExpect(status().isCreated());
    }

    @Test
    void unknownBookIs404AndMissingBookIdIs400() throws Exception {
        TestUsers.RegisteredUser u = TestUsers.register(mockMvc, TestUsers.uniqueEmail());
        mockMvc.perform(post("/api/v1/wishlist").with(bearer(u.token())).contentType(MediaType.APPLICATION_JSON)
                        .content(add(999999L)))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        mockMvc.perform(post("/api/v1/wishlist").with(bearer(u.token())).contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[?(@.field=='bookId')]").isNotEmpty());
    }

    @Test
    void wishlistsAreIsolatedPerUserAndRequireAuth() throws Exception {
        Book b = book(SeedData.ART_OF_FOCUS_SLUG);
        TestUsers.RegisteredUser u = TestUsers.register(mockMvc, TestUsers.uniqueEmail());
        TestUsers.RegisteredUser other = TestUsers.register(mockMvc, TestUsers.uniqueEmail());
        mockMvc.perform(post("/api/v1/wishlist").with(bearer(u.token())).contentType(MediaType.APPLICATION_JSON).content(add(b.getId())));
        mockMvc.perform(get("/api/v1/wishlist").with(bearer(other.token()))).andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(get("/api/v1/wishlist")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/wishlist").contentType(MediaType.APPLICATION_JSON).content(add(b.getId())))
                .andExpect(status().isUnauthorized());
    }
}
