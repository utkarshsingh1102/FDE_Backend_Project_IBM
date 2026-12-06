package com.bookworm.bookstore.catalog;

import com.bookworm.bookstore.support.AuthSupport;
import com.bookworm.bookstore.support.IntegrationTest;
import com.bookworm.bookstore.support.SeedData;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** IT-CAT-01 — /categories. */
@IntegrationTest
class CategoryControllerTest {

    @Autowired MockMvc mockMvc;
    @Autowired SeedLookup seed;

    @Test
    void listsAllCategoriesOrderedBySortOrder() throws Exception {
        mockMvc.perform(get("/api/v1/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(SeedData.CATEGORY_COUNT)))
                .andExpect(jsonPath("$[0].slug").value("romance"))
                .andExpect(jsonPath("$[0].sortOrder").value(1))
                .andExpect(jsonPath("$[0].parentId").value(seed.categoryId("fiction").intValue()))
                .andExpect(jsonPath("$[?(@.showInMenu == true)]", hasSize(19)));
    }

    @Test
    void bookCountDependsOnEntitlement() throws Exception {
        mockMvc.perform(get("/api/v1/categories"))
                .andExpect(jsonPath("$[?(@.slug == 'self-help')].bookCount").value(5));
        mockMvc.perform(get("/api/v1/categories").with(AuthSupport.asCustomer(seed.readerId())))
                .andExpect(jsonPath("$[?(@.slug == 'self-help')].bookCount").value(6));
    }

    @Test
    void getBySlug() throws Exception {
        mockMvc.perform(get("/api/v1/categories/self-help"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Self-help"))
                .andExpect(jsonPath("$.bookCount").value(5));
    }

    @Test
    void unknownSlugIsProblemDetail404() throws Exception {
        mockMvc.perform(get("/api/v1/categories/unknown"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }
}
