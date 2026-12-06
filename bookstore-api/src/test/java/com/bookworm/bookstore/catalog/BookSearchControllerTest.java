package com.bookworm.bookstore.catalog;

import com.bookworm.bookstore.support.AuthSupport;
import com.bookworm.bookstore.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** IT-CAT-02 — GET /books search, filters, sort, paging, entitlement. */
@IntegrationTest
class BookSearchControllerTest {

    @Autowired MockMvc mockMvc;
    @Autowired SeedLookup seed;

    @Test
    void defaultPageForGuestAndCustomer() throws Exception {
        mockMvc.perform(get("/api/v1/books"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.totalElements").value(24))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.content", hasSize(20)))
                .andExpect(jsonPath("$.first").value(true))
                .andExpect(jsonPath("$.content[0].estimatedDeliveryDate").exists());
        mockMvc.perform(get("/api/v1/books").with(AuthSupport.asCustomer(seed.readerId())))
                .andExpect(jsonPath("$.totalElements").value(26));
    }

    @Test
    void defaultRelevanceWithoutQueryIsBestSelling() throws Exception {
        mockMvc.perform(get("/api/v1/books"))
                .andExpect(jsonPath("$.content[0].title").value("The Midnight Hour"));
    }

    @Test
    void textSearchRanksTitleMatchesFirst() throws Exception {
        mockMvc.perform(get("/api/v1/books").param("q", "focus"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].title").value("The Art of Focus"));
        // author name match, case-insensitive
        mockMvc.perform(get("/api/v1/books").param("q", "DANIEL reed"))
                .andExpect(jsonPath("$.totalElements").value(2));
        // short description match
        mockMvc.perform(get("/api/v1/books").param("q", "declutter"))
                .andExpect(jsonPath("$.content[0].title").value("Joy of Minimalism"));
        // like wildcards are literal
        mockMvc.perform(get("/api/v1/books").param("q", "%"))
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void categoryFilterIncludesChildrenAndHonoursEntitlement() throws Exception {
        mockMvc.perform(get("/api/v1/books").param("category", "self-help"))
                .andExpect(jsonPath("$.totalElements").value(5))
                .andExpect(jsonPath("$.content[*].title", not(hasItem("The Art of Focus - Collector's Edition"))));
        mockMvc.perform(get("/api/v1/books").param("category", "self-help").with(AuthSupport.asCustomer(seed.readerId())))
                .andExpect(jsonPath("$.totalElements").value(6))
                .andExpect(jsonPath("$.content[*].title", hasItem("The Art of Focus - Collector's Edition")));
        mockMvc.perform(get("/api/v1/books").param("category", "fiction").param("size", "100"))
                .andExpect(jsonPath("$.content[*].title", hasItem("Dragons of Eldoria")))
                .andExpect(jsonPath("$.content[*].title", not(hasItem("The Art of Focus"))));
        mockMvc.perform(get("/api/v1/books").param("category", "no-such-category"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void multiValueFormatFilter() throws Exception {
        mockMvc.perform(get("/api/v1/books").param("format", "EBOOK").param("format", "HARDCOVER"))
                .andExpect(jsonPath("$.totalElements").value(6))
                .andExpect(jsonPath("$.content[?(@.format == 'PAPERBACK')]", hasSize(0)));
        mockMvc.perform(get("/api/v1/books").param("format", "EBOOK"))
                .andExpect(jsonPath("$.totalElements").value(2));
    }

    @Test
    void priceRatingLanguageAndStockFilters() throws Exception {
        mockMvc.perform(get("/api/v1/books").param("minPrice", "100").param("maxPrice", "300").param("size", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.price < 100 || @.price > 300)]", hasSize(0)))
                .andExpect(jsonPath("$.totalElements").value(10));
        mockMvc.perform(get("/api/v1/books").param("language", "Hindi"))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Gulmohar Ki Chhaon"));
        mockMvc.perform(get("/api/v1/books").param("minRating", "4.7").param("size", "100"))
                .andExpect(jsonPath("$.content[?(@.ratingAverage < 4.7)]", hasSize(0)))
                .andExpect(jsonPath("$.totalElements").value(2));
        mockMvc.perform(get("/api/v1/books").param("inStock", "true"))
                .andExpect(jsonPath("$.content[?(@.inStock == false)]", hasSize(0)));
        mockMvc.perform(get("/api/v1/books").param("authorId", seed.authorId("daniel-reed").toString()))
                .andExpect(jsonPath("$.totalElements").value(2));
        mockMvc.perform(get("/api/v1/books").param("publisherId", seed.publisherId("abc-publishers").toString()))
                .andExpect(jsonPath("$.totalElements").value(4));
    }

    @Test
    void sortOrders() throws Exception {
        mockMvc.perform(get("/api/v1/books").param("sort", "price_asc"))
                .andExpect(jsonPath("$.content[0].title").value("The Vanishing House"))
                .andExpect(jsonPath("$.content[0].price").value(99.0));
        mockMvc.perform(get("/api/v1/books").param("sort", "price_desc"))
                .andExpect(jsonPath("$.content[0].title").value("Steel and Silk"));
        mockMvc.perform(get("/api/v1/books").param("sort", "rating"))
                .andExpect(jsonPath("$.content[0].title").value("Joy of Minimalism"));
        mockMvc.perform(get("/api/v1/books").param("sort", "newest"))
                .andExpect(jsonPath("$.content[0].title").value("The Lost Kitten"));
        mockMvc.perform(get("/api/v1/books").param("sort", "bestselling"))
                .andExpect(jsonPath("$.content[0].title").value("The Midnight Hour"));
    }

    @Test
    void pageSizeIsClampedAndPagingWorks() throws Exception {
        mockMvc.perform(get("/api/v1/books").param("size", "500"))
                .andExpect(jsonPath("$.size").value(100))
                .andExpect(jsonPath("$.content", hasSize(24)));
        mockMvc.perform(get("/api/v1/books").param("page", "1").param("size", "10"))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.content", hasSize(10)))
                .andExpect(jsonPath("$.last").value(false));
    }

    @Test
    void minPriceAboveMaxPriceIs400() throws Exception {
        mockMvc.perform(get("/api/v1/books").param("minPrice", "500").param("maxPrice", "100"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value("minPrice"));
    }

    @Test
    void unknownSortAndFormatAre400() throws Exception {
        mockMvc.perform(get("/api/v1/books").param("sort", "cheapest"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
        mockMvc.perform(get("/api/v1/books").param("format", "AUDIO"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
    }
}
