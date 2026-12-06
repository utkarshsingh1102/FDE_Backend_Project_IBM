package com.bookworm.bookstore.catalog;

import com.bookworm.bookstore.support.AuthSupport;
import com.bookworm.bookstore.support.IntegrationTest;
import com.bookworm.bookstore.support.SeedData;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.lessThanOrEqualTo;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** IT-CAT-04 — /books/{id}/related and /sections/*. Acceptance values of 03 §7 WP2 (clock 2026-12-07). */
@IntegrationTest
class RelatedAndSectionsControllerTest {

    @Autowired MockMvc mockMvc;
    @Autowired SeedLookup seed;

    @Test
    void bestsellersForGuest() throws Exception {
        mockMvc.perform(get("/api/v1/sections/bestsellers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(10)))
                .andExpect(jsonPath("$[0].title").value("The Midnight Hour"))
                .andExpect(jsonPath("$[1].title").value("Beneath the Stars"))
                .andExpect(jsonPath("$[2].title").value("The Final Frontier"));
        mockMvc.perform(get("/api/v1/sections/bestsellers").param("limit", "2"))
                .andExpect(jsonPath("$", hasSize(2)));
    }

    @Test
    void newLaunchesForGuest() throws Exception {
        mockMvc.perform(get("/api/v1/sections/new-launches"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(10)))
                .andExpect(jsonPath("$[0].title").value("The Lost Kitten"))
                .andExpect(jsonPath("$[1].title").value("Joy of Minimalism"))
                .andExpect(jsonPath("$[2].title").value("The Vanishing House"))
                .andExpect(jsonPath("$[3].title").value("Ink and Thunder"))
                // filled newest-first; members-only editions are not visible to guests
                .andExpect(jsonPath("$[4].title").value("Starlight Academy"))
                .andExpect(jsonPath("$[*].title", not(hasItem("Beneath the Stars - Signed Edition"))));
    }

    @Test
    void recommendedForReaderUsesHistoryAndFollowedWriters() throws Exception {
        mockMvc.perform(get("/api/v1/sections/recommended").with(AuthSupport.asCustomer(seed.readerId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].title").value("Meditations for the Modern Mind"))
                .andExpect(jsonPath("$[*].title", not(hasItem("Joy of Minimalism"))))
                .andExpect(jsonPath("$", hasSize(10)));
    }

    @Test
    void recommendedForGuestIsTopRated() throws Exception {
        mockMvc.perform(get("/api/v1/sections/recommended").param("limit", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].title").value("Joy of Minimalism"))
                .andExpect(jsonPath("$", hasSize(3)));
    }

    @Test
    void sectionLimitIsValidated() throws Exception {
        mockMvc.perform(get("/api/v1/sections/bestsellers").param("limit", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        mockMvc.perform(get("/api/v1/sections/new-launches").param("limit", "51"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void relatedBooksAreDisjointAndExcludeTheBook() throws Exception {
        Long joy = seed.bookId(SeedData.JOY_OF_MINIMALISM_SLUG);
        String body = mockMvc.perform(get("/api/v1/books/{id}/related", joy))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.relatedReads[0].title").value("Meditations for the Modern Mind"))
                .andExpect(jsonPath("$.relatedReads", hasSize(4)))
                .andExpect(jsonPath("$.relatedReads[*].id", not(hasItem(joy.intValue()))))
                .andExpect(jsonPath("$.upSell[*].id", not(hasItem(joy.intValue()))))
                .andExpect(jsonPath("$.crossSell[*].id", not(hasItem(joy.intValue()))))
                .andExpect(jsonPath("$.crossSell", hasSize(4)))
                .andReturn().getResponse().getContentAsString();
        var ctx = com.jayway.jsonpath.JsonPath.parse(body);
        java.util.List<Integer> all = new java.util.ArrayList<>();
        for (String list : new String[]{"relatedReads", "upSell", "crossSell"}) {
            all.addAll(ctx.<java.util.List<Integer>>read("$." + list + "[*].id"));
        }
        org.assertj.core.api.Assertions.assertThat(all).doesNotHaveDuplicates();
    }

    @Test
    void upSellIsPricedAboveAndAtMostDoubleInSamePrimaryCategory() throws Exception {
        // Art of Learning (259, self-help): upsell candidates are self-help books priced in (259, 518]
        Long learning = seed.bookId("the-art-of-learning");
        mockMvc.perform(get("/api/v1/books/{id}/related", learning).param("limit", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.upSell[?(@.price <= 259 || @.price > 518)]", hasSize(0)));
    }

    @Test
    void limitIsHonouredAndValidated() throws Exception {
        Long joy = seed.bookId(SeedData.JOY_OF_MINIMALISM_SLUG);
        mockMvc.perform(get("/api/v1/books/{id}/related", joy).param("limit", "1"))
                .andExpect(jsonPath("$.relatedReads", hasSize(1)))
                .andExpect(jsonPath("$.upSell.length()", lessThanOrEqualTo(1)))
                .andExpect(jsonPath("$.crossSell", hasSize(1)));
        mockMvc.perform(get("/api/v1/books/{id}/related", joy).param("limit", "21"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void relatedHidesMembersOnlyBooksFromGuestsAndUnknownIs404() throws Exception {
        Long focus = seed.bookId(SeedData.ART_OF_FOCUS_SLUG);
        mockMvc.perform(get("/api/v1/books/{id}/related", focus).param("limit", "20"))
                .andExpect(jsonPath("$.relatedReads[*].title", not(hasItem("The Art of Focus - Collector's Edition"))));
        mockMvc.perform(get("/api/v1/books/{id}/related", focus).param("limit", "20")
                        .with(AuthSupport.asCustomer(seed.readerId())))
                .andExpect(jsonPath("$.relatedReads[0].title").value("The Art of Focus - Collector's Edition"));
        mockMvc.perform(get("/api/v1/books/{id}/related", seed.bookId(SeedData.ART_OF_FOCUS_COLLECTORS_SLUG)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/books/999999/related"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }
}
