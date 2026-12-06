package com.bookworm.bookstore.admin.catalog;

import com.bookworm.bookstore.catalog.SeedLookup;
import com.bookworm.bookstore.support.AuthSupport;
import com.bookworm.bookstore.support.IntegrationTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** IT-ADM-02 — /admin/categories, /admin/authors, /admin/publishers. Each test rolls back. */
@IntegrationTest
@Transactional
class AdminMasterDataControllerTest {

    @Autowired MockMvc mockMvc;
    @Autowired SeedLookup seed;

    private long createId(String path, String json) throws Exception {
        String response = mockMvc.perform(post(path).with(AuthSupport.asAdmin(1L))
                        .contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }

    // ---------------------------------------------------------------- categories

    @Test
    void categoryCreateWithAutoSlugAndParent() throws Exception {
        mockMvc.perform(post("/api/v1/admin/categories").with(AuthSupport.asAdmin(1L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Business & Money\",\"description\":\"Money\",\"parentId\":"
                                + seed.categoryId("non-fiction") + ",\"sortOrder\":20}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", containsString("/api/v1/admin/categories/")))
                .andExpect(jsonPath("$.slug").value("business-money"))
                .andExpect(jsonPath("$.parentId").value(seed.categoryId("non-fiction")))
                .andExpect(jsonPath("$.showInMenu").value(true))
                .andExpect(jsonPath("$.sortOrder").value(20))
                .andExpect(jsonPath("$.bookCount").value(0));
        mockMvc.perform(get("/api/v1/categories/business-money"))
                .andExpect(status().isOk());
    }

    @Test
    void categoryDuplicateSlugIs409AndUnknownParentIs404() throws Exception {
        mockMvc.perform(post("/api/v1/admin/categories").with(AuthSupport.asAdmin(1L))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Self help again\",\"slug\":\"self-help\"}"))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("SLUG_ALREADY_EXISTS"));
        mockMvc.perform(post("/api/v1/admin/categories").with(AuthSupport.asAdmin(1L))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Orphan\",\"parentId\":999999}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/v1/admin/categories").with(AuthSupport.asAdmin(1L))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"\",\"slug\":\"Bad Slug\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void categoryUpdateRules() throws Exception {
        long id = createId("/api/v1/admin/categories", "{\"name\":\"Temp Cat\"}");
        mockMvc.perform(put("/api/v1/admin/categories/{id}", id).with(AuthSupport.asAdmin(1L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Temp Cat 2\",\"showInMenu\":false,\"sortOrder\":5}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Temp Cat 2"))
                .andExpect(jsonPath("$.slug").value("temp-cat"))
                .andExpect(jsonPath("$.showInMenu").value(false));
        // own parent
        mockMvc.perform(put("/api/v1/admin/categories/{id}", id).with(AuthSupport.asAdmin(1L))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"x\",\"parentId\":" + id + "}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("parentId"));
        // under its own descendant
        long child = createId("/api/v1/admin/categories", "{\"name\":\"Temp Child\",\"parentId\":" + id + "}");
        mockMvc.perform(put("/api/v1/admin/categories/{id}", id).with(AuthSupport.asAdmin(1L))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"x\",\"parentId\":" + child + "}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/v1/admin/categories/999999").with(AuthSupport.asAdmin(1L))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"x\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void categoryDeleteBlockedWhenUsedOrParentAllowedWhenUnused() throws Exception {
        // tagged / primary category of books
        mockMvc.perform(delete("/api/v1/admin/categories/{id}", seed.categoryId("self-help")).with(AuthSupport.asAdmin(1L)))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("RESOURCE_IN_USE"));
        // has children but no books as primary... fiction is a tag on many books and a parent
        mockMvc.perform(delete("/api/v1/admin/categories/{id}", seed.categoryId("fiction")).with(AuthSupport.asAdmin(1L)))
                .andExpect(status().isConflict());
        // unused leaf with a child is blocked, then deletable once the child is gone
        long parent = createId("/api/v1/admin/categories", "{\"name\":\"Delete Parent\"}");
        long child = createId("/api/v1/admin/categories", "{\"name\":\"Delete Child\",\"parentId\":" + parent + "}");
        mockMvc.perform(delete("/api/v1/admin/categories/{id}", parent).with(AuthSupport.asAdmin(1L)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RESOURCE_IN_USE"));
        mockMvc.perform(delete("/api/v1/admin/categories/{id}", child).with(AuthSupport.asAdmin(1L)))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/v1/admin/categories/{id}", parent).with(AuthSupport.asAdmin(1L)))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/v1/admin/categories/{id}", parent).with(AuthSupport.asAdmin(1L)))
                .andExpect(status().isNotFound());
    }

    // ---------------------------------------------------------------- authors

    @Test
    void authorCrudAndDeleteRules() throws Exception {
        String created = mockMvc.perform(post("/api/v1/admin/authors").with(AuthSupport.asAdmin(1L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Kavya Menon\",\"bio\":\"Essayist and novelist.\",\"photoUrl\":\"https://placehold.co/200x200?text=KM\"}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", containsString("/api/v1/admin/authors/")))
                .andExpect(jsonPath("$.slug").value("kavya-menon"))
                .andExpect(jsonPath("$.bookCount").value(0))
                .andExpect(jsonPath("$.followerCount").value(0))
                .andExpect(jsonPath("$.followedByMe").value(false))
                .andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(created, "$.id")).longValue();

        mockMvc.perform(post("/api/v1/admin/authors").with(AuthSupport.asAdmin(1L))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Kavya Menon\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SLUG_ALREADY_EXISTS"));

        mockMvc.perform(put("/api/v1/admin/authors/{id}", id).with(AuthSupport.asAdmin(1L))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Kavya M.\",\"bio\":\"New bio\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Kavya M."))
                .andExpect(jsonPath("$.slug").value("kavya-menon"))
                .andExpect(jsonPath("$.bio").value("New bio"));
        mockMvc.perform(get("/api/v1/authors/{id}", id)).andExpect(jsonPath("$.name").value("Kavya M."));

        // author with books is protected
        mockMvc.perform(delete("/api/v1/admin/authors/{id}", seed.authorId("daniel-reed")).with(AuthSupport.asAdmin(1L)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RESOURCE_IN_USE"));
        mockMvc.perform(delete("/api/v1/admin/authors/{id}", id).with(AuthSupport.asAdmin(1L)))
                .andExpect(status().isNoContent());
        mockMvc.perform(put("/api/v1/admin/authors/{id}", id).with(AuthSupport.asAdmin(1L))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"x\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/v1/admin/authors/{id}", id).with(AuthSupport.asAdmin(1L)))
                .andExpect(status().isNotFound());
    }

    // ---------------------------------------------------------------- publishers

    @Test
    void publisherCrudAndDeleteRules() throws Exception {
        String created = mockMvc.perform(post("/api/v1/admin/publishers").with(AuthSupport.asAdmin(1L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Monsoon Press\",\"description\":\"Regional fiction\",\"website\":\"https://monsoon.example.com\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.slug").value("monsoon-press"))
                .andExpect(jsonPath("$.bookCount").value(0))
                .andExpect(jsonPath("$.website").value("https://monsoon.example.com"))
                .andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(created, "$.id")).longValue();

        mockMvc.perform(post("/api/v1/admin/publishers").with(AuthSupport.asAdmin(1L))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Other\",\"slug\":\"monsoon-press\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SLUG_ALREADY_EXISTS"));

        mockMvc.perform(put("/api/v1/admin/publishers/{id}", id).with(AuthSupport.asAdmin(1L))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Monsoon Press Ltd\",\"slug\":\"monsoon-ltd\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slug").value("monsoon-ltd"));

        mockMvc.perform(delete("/api/v1/admin/publishers/{id}", seed.publisherId("abc-publishers")).with(AuthSupport.asAdmin(1L)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RESOURCE_IN_USE"));
        mockMvc.perform(delete("/api/v1/admin/publishers/{id}", id).with(AuthSupport.asAdmin(1L)))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/v1/admin/publishers/{id}", id).with(AuthSupport.asAdmin(1L)))
                .andExpect(status().isNotFound());
    }

    @Test
    void customerAndGuestAreRejected() throws Exception {
        mockMvc.perform(post("/api/v1/admin/authors").with(AuthSupport.asCustomer(seed.readerId()))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"X Y\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/admin/publishers").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"X Y\"}"))
                .andExpect(status().isUnauthorized());
    }
}
