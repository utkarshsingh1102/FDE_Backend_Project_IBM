package com.bookworm.bookstore.admin.catalog;

import com.bookworm.bookstore.catalog.SeedLookup;
import com.bookworm.bookstore.support.AuthSupport;
import com.bookworm.bookstore.support.IntegrationTest;
import com.bookworm.bookstore.support.SeedData;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** IT-ADM-01 — /admin/books*. Each test rolls back. */
@IntegrationTest
@Transactional
class AdminBookControllerTest {

    static final String BOOKS = "/api/v1/admin/books";

    @Autowired MockMvc mockMvc;
    @Autowired SeedLookup seed;

    private String bookJson(String isbn, String title, Long authorId) {
        return """
                {"catalogId":%d,"isbn":"%s","title":"%s","shortDescription":"Small daily habits for a calmer mind.",
                 "description":"A gentle guide.","authorId":%d,"publisherId":%d,"primaryCategoryId":%d,
                 "categoryIds":[%d],"format":"PAPERBACK","language":"English","pageCount":180,"price":299,
                 "stockQuantity":50,"publishedDate":"2026-12-01","coverFrontUrl":"https://placehold.co/300x450?text=q",
                 "coverBackUrl":"https://placehold.co/300x450?text=qb","deliveryDays":3,"active":true}
                """.formatted(seed.catalogId(SeedData.MAIN_CATALOG_SLUG), isbn, title, authorId,
                seed.publisherId("abc-publishers"), seed.categoryId("self-help"), seed.categoryId("non-fiction"));
    }

    private Long create(String isbn, String title) throws Exception {
        String response = mockMvc.perform(post(BOOKS).with(AuthSupport.asAdmin(1L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookJson(isbn, title, seed.authorId("daniel-reed"))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }

    @Test
    void customerCannotUseAdminBooks() throws Exception {
        mockMvc.perform(get(BOOKS).with(AuthSupport.asCustomer(seed.readerId())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void createBookIsVisibleInTheStorefront() throws Exception {
        mockMvc.perform(post(BOOKS).with(AuthSupport.asAdmin(1L)).contentType(MediaType.APPLICATION_JSON)
                        .content(bookJson("978-93-90001-99-9", "The Quiet Habit", seed.authorId("daniel-reed"))))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", containsString("/api/v1/admin/books/")))
                .andExpect(jsonPath("$.title").value("The Quiet Habit"))
                .andExpect(jsonPath("$.slug").value("the-quiet-habit"))
                .andExpect(jsonPath("$.price").value(299.0))
                .andExpect(jsonPath("$.stockQuantity").value(50))
                .andExpect(jsonPath("$.copiesSold").value(0))
                .andExpect(jsonPath("$.ratingCount").value(0))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.membersOnly").value(false))
                // categories = primary U categoryIds
                .andExpect(jsonPath("$.tags[*].slug", hasItem("self-help")))
                .andExpect(jsonPath("$.tags[*].slug", hasItem("non-fiction")))
                .andExpect(jsonPath("$.breadcrumb[1].slug").value("self-help"));

        mockMvc.perform(get("/api/v1/books").param("q", "quiet habit"))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("The Quiet Habit"));
        mockMvc.perform(get("/api/v1/categories/self-help"))
                .andExpect(jsonPath("$.bookCount").value(6));
    }

    @Test
    void explicitSlugIsHonouredAndDuplicatesAre409() throws Exception {
        String withSlug = bookJson("978-93-90001-98-2", "Another Title", seed.authorId("daniel-reed"))
                .replace("\"title\"", "\"slug\":\"custom-slug\",\"title\"");
        mockMvc.perform(post(BOOKS).with(AuthSupport.asAdmin(1L)).contentType(MediaType.APPLICATION_JSON)
                        .content(withSlug))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.slug").value("custom-slug"));
        mockMvc.perform(post(BOOKS).with(AuthSupport.asAdmin(1L)).contentType(MediaType.APPLICATION_JSON)
                        .content(withSlug.replace("978-93-90001-98-2", "978-93-90001-97-5")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SLUG_ALREADY_EXISTS"));
    }

    @Test
    void duplicateIsbnIs409() throws Exception {
        mockMvc.perform(post(BOOKS).with(AuthSupport.asAdmin(1L)).contentType(MediaType.APPLICATION_JSON)
                        .content(bookJson(SeedData.ART_OF_FOCUS_ISBN, "Brand New Title", seed.authorId("daniel-reed"))))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("ISBN_ALREADY_EXISTS"));
    }

    @Test
    void unknownReferencesAre404() throws Exception {
        mockMvc.perform(post(BOOKS).with(AuthSupport.asAdmin(1L)).contentType(MediaType.APPLICATION_JSON)
                        .content(bookJson("978-93-90001-96-8", "Ghost Author", 999999L)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        mockMvc.perform(post(BOOKS).with(AuthSupport.asAdmin(1L)).contentType(MediaType.APPLICATION_JSON)
                        .content(bookJson("978-93-90001-95-1", "Ghost Category", seed.authorId("daniel-reed"))
                                .replace("\"categoryIds\":[", "\"categoryIds\":[999999,")))
                .andExpect(status().isNotFound());
    }

    @Test
    void validationErrorsAre400() throws Exception {
        mockMvc.perform(post(BOOKS).with(AuthSupport.asAdmin(1L)).contentType(MediaType.APPLICATION_JSON)
                        .content(bookJson("bad", "", seed.authorId("daniel-reed")).replace("\"price\":299", "\"price\":0")))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[*].field", hasItem("isbn")))
                .andExpect(jsonPath("$.errors[*].field", hasItem("title")))
                .andExpect(jsonPath("$.errors[*].field", hasItem("price")));
    }

    @Test
    void updateReplacesTheBook() throws Exception {
        Long id = create("978-93-90001-94-4", "Draft Title");
        String updated = bookJson("978-93-90001-94-4", "Final Title", seed.authorId("raj-patel"))
                .replace("\"price\":299", "\"price\":349.5").replace("\"stockQuantity\":50", "\"stockQuantity\":7");
        mockMvc.perform(put(BOOKS + "/{id}", id).with(AuthSupport.asAdmin(1L)).contentType(MediaType.APPLICATION_JSON)
                        .content(updated))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Final Title"))
                .andExpect(jsonPath("$.slug").value("draft-title"))
                .andExpect(jsonPath("$.author.name").value("Raj Patel"))
                .andExpect(jsonPath("$.price").value(349.5))
                .andExpect(jsonPath("$.stockQuantity").value(7));
        // ISBN owned by another book
        mockMvc.perform(put(BOOKS + "/{id}", id).with(AuthSupport.asAdmin(1L)).contentType(MediaType.APPLICATION_JSON)
                        .content(bookJson(SeedData.ART_OF_FOCUS_ISBN, "Final Title", seed.authorId("raj-patel"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ISBN_ALREADY_EXISTS"));
        mockMvc.perform(put(BOOKS + "/999999").with(AuthSupport.asAdmin(1L)).contentType(MediaType.APPLICATION_JSON)
                        .content(updated))
                .andExpect(status().isNotFound());
    }

    @Test
    void stockPatch() throws Exception {
        Long id = create("978-93-90001-93-7", "Stock Title");
        mockMvc.perform(patch(BOOKS + "/{id}/stock", id).with(AuthSupport.asAdmin(1L))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"stockQuantity\":150}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stockQuantity").value(150))
                .andExpect(jsonPath("$.inStock").value(true));
        mockMvc.perform(patch(BOOKS + "/{id}/stock", id).with(AuthSupport.asAdmin(1L))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"stockQuantity\":0}"))
                .andExpect(jsonPath("$.inStock").value(false));
        mockMvc.perform(patch(BOOKS + "/{id}/stock", id).with(AuthSupport.asAdmin(1L))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"stockQuantity\":-1}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(patch(BOOKS + "/999999/stock").with(AuthSupport.asAdmin(1L))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"stockQuantity\":1}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void softDeleteHidesBookFromStorefrontButNotFromAdmin() throws Exception {
        Long id = create("978-93-90001-92-0", "Doomed Title");
        mockMvc.perform(get("/api/v1/books/{id}", id)).andExpect(status().isOk());

        mockMvc.perform(delete(BOOKS + "/{id}", id).with(AuthSupport.asAdmin(1L)))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/books/{id}", id)).andExpect(status().isNotFound());
        mockMvc.perform(get(BOOKS + "/{id}", id).with(AuthSupport.asAdmin(1L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
        mockMvc.perform(get(BOOKS).with(AuthSupport.asAdmin(1L)).param("active", "false"))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(id));
        mockMvc.perform(delete(BOOKS + "/999999").with(AuthSupport.asAdmin(1L)))
                .andExpect(status().isNotFound());
    }

    @Test
    void adminListIncludesEverythingAndFilters() throws Exception {
        mockMvc.perform(get(BOOKS).with(AuthSupport.asAdmin(1L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(SeedData.BOOK_COUNT))
                .andExpect(jsonPath("$.content[0].isbn").exists())
                .andExpect(jsonPath("$.content[0].stockQuantity").exists());
        mockMvc.perform(get(BOOKS).with(AuthSupport.asAdmin(1L))
                        .param("catalogId", seed.catalogId(SeedData.MEMBERS_CATALOG_SLUG).toString()))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].membersOnly").value(true));
        mockMvc.perform(get(BOOKS).with(AuthSupport.asAdmin(1L)).param("q", "978-93-90001-07"))
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].title").value("Joy of Minimalism"));
        mockMvc.perform(get(BOOKS).with(AuthSupport.asAdmin(1L)).param("q", "daniel").param("active", "true"))
                .andExpect(jsonPath("$.totalElements").value(2));
        mockMvc.perform(get(BOOKS + "/999999").with(AuthSupport.asAdmin(1L)))
                .andExpect(status().isNotFound());
    }
}
