package com.bookworm.bookstore.catalog;

import com.bookworm.bookstore.support.AuthSupport;
import com.bookworm.bookstore.support.IntegrationTest;
import com.bookworm.bookstore.support.SeedData;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** IT-CAT-03 — GET /books/{id}. */
@IntegrationTest
class BookDetailControllerTest {

    @Autowired MockMvc mockMvc;
    @Autowired SeedLookup seed;

    @Test
    void joyOfMinimalismDetail() throws Exception {
        Long id = seed.bookId(SeedData.JOY_OF_MINIMALISM_SLUG);
        mockMvc.perform(get("/api/v1/books/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.title").value("Joy of Minimalism"))
                .andExpect(jsonPath("$.isbn").value(SeedData.JOY_OF_MINIMALISM_ISBN))
                .andExpect(jsonPath("$.author.name").value("Daniel Reed"))
                .andExpect(jsonPath("$.authorBio").exists())
                .andExpect(jsonPath("$.publisher.name").value("ABC Publishers"))
                .andExpect(jsonPath("$.breadcrumb", hasSize(2)))
                .andExpect(jsonPath("$.breadcrumb[0].name").value("Non-Fiction"))
                .andExpect(jsonPath("$.breadcrumb[1].name").value("Self-help"))
                .andExpect(jsonPath("$.primaryCategory.slug").value("self-help"))
                .andExpect(jsonPath("$.copiesSold").value(145))
                .andExpect(jsonPath("$.ratingCount").value(96))
                .andExpect(jsonPath("$.coverBackUrl", containsString("joy-of-minimalism-back")))
                .andExpect(jsonPath("$.estimatedDeliveryDate").value("2026-12-10"))
                .andExpect(jsonPath("$.deliveryDays").value(2))
                .andExpect(jsonPath("$.inStock").value(true))
                .andExpect(jsonPath("$.membersOnly").value(false))
                .andExpect(jsonPath("$.active").value(true));
    }

    @Test
    void membersOnlyBookIsHiddenFromGuests() throws Exception {
        Long id = seed.bookId(SeedData.ART_OF_FOCUS_COLLECTORS_SLUG);
        mockMvc.perform(get("/api/v1/books/{id}", id))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        mockMvc.perform(get("/api/v1/books/{id}", id).with(AuthSupport.asCustomer(seed.readerId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.membersOnly").value(true));
    }

    @Test
    void unknownBookIs404() throws Exception {
        mockMvc.perform(get("/api/v1/books/999999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }
}
