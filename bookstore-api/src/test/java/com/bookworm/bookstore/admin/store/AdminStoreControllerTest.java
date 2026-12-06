package com.bookworm.bookstore.admin.store;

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
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** IT-STO-01 — /admin/stores*, /admin/catalogs/*. Each test rolls back. */
@IntegrationTest
@Transactional
class AdminStoreControllerTest {

    static final String STORES = "/api/v1/admin/stores";

    @Autowired MockMvc mockMvc;
    @Autowired SeedLookup seed;

    // ---------------------------------------------------------------- security

    @Test
    void customerGets403ProblemDetailAndGuestGets401() throws Exception {
        mockMvc.perform(get(STORES).with(AuthSupport.asCustomer(seed.readerId())))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(get(STORES))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    // ---------------------------------------------------------------- stores

    @Test
    void listsSeedStoresWithCatalogCounts() throws Exception {
        mockMvc.perform(get(STORES).with(AuthSupport.asAdmin(1L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[?(@.code == 'BW-ONLINE')].isDefault").value(true))
                .andExpect(jsonPath("$[?(@.code == 'BW-ONLINE')].catalogCount").value(2))
                .andExpect(jsonPath("$[?(@.code == 'BW-CAMPUS')].isDefault").value(false));
    }

    @Test
    void createStoreCreatesItsPolicy() throws Exception {
        String body = """
                {"code":"BW-EXPO","name":"Book Worm Expo","description":"Book fair store","active":true,"makeDefault":false}
                """;
        String response = mockMvc.perform(post(STORES).with(AuthSupport.asAdmin(1L))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", containsString("/api/v1/admin/stores/")))
                .andExpect(jsonPath("$.code").value("BW-EXPO"))
                .andExpect(jsonPath("$.isDefault").value(false))
                .andExpect(jsonPath("$.catalogCount").value(0))
                .andReturn().getResponse().getContentAsString();
        Number id = JsonPath.read(response, "$.id");

        mockMvc.perform(get(STORES + "/{id}/policy", id).with(AuthSupport.asAdmin(1L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.storeId").value(id.intValue()))
                .andExpect(jsonPath("$.cancellationWindowHours").value(48))
                .andExpect(jsonPath("$.freeDeliveryThreshold").value(499.0));
        // the public policy still comes from the default store
        mockMvc.perform(get("/api/v1/store/policy"))
                .andExpect(jsonPath("$.storeId").value(seed.storeId(SeedData.DEFAULT_STORE_CODE)));
    }

    @Test
    void duplicateStoreCodeIs409AndInvalidCodeIs400() throws Exception {
        mockMvc.perform(post(STORES).with(AuthSupport.asAdmin(1L)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"BW-ONLINE\",\"name\":\"Dup\"}"))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("SLUG_ALREADY_EXISTS"));
        mockMvc.perform(post(STORES).with(AuthSupport.asAdmin(1L)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"bad code\",\"name\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors", hasSize(2)));
    }

    @Test
    void makeDefaultMovesTheDefaultFlag() throws Exception {
        String body = """
                {"code":"BW-NEW","name":"New default","makeDefault":true}
                """;
        String response = mockMvc.perform(post(STORES).with(AuthSupport.asAdmin(1L))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.isDefault").value(true))
                .andReturn().getResponse().getContentAsString();
        Number newId = JsonPath.read(response, "$.id");

        mockMvc.perform(get(STORES).with(AuthSupport.asAdmin(1L)))
                .andExpect(jsonPath("$[?(@.isDefault == true)]", hasSize(1)))
                .andExpect(jsonPath("$[?(@.code == 'BW-ONLINE')].isDefault").value(false));
        mockMvc.perform(get("/api/v1/store/policy"))
                .andExpect(jsonPath("$.storeId").value(newId.intValue()));

        // switching back via PUT makeDefault=true
        Long online = seed.storeId(SeedData.DEFAULT_STORE_CODE);
        mockMvc.perform(put(STORES + "/{id}", online).with(AuthSupport.asAdmin(1L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"BW-ONLINE\",\"name\":\"Book Worm Online\",\"makeDefault\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isDefault").value(true));
        mockMvc.perform(get(STORES).with(AuthSupport.asAdmin(1L)))
                .andExpect(jsonPath("$[?(@.isDefault == true)]", hasSize(1)));
    }

    @Test
    void unsettingTheOnlyDefaultIsIgnored() throws Exception {
        Long online = seed.storeId(SeedData.DEFAULT_STORE_CODE);
        mockMvc.perform(put(STORES + "/{id}", online).with(AuthSupport.asAdmin(1L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"BW-ONLINE\",\"name\":\"Renamed Online\",\"makeDefault\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Renamed Online"))
                .andExpect(jsonPath("$.isDefault").value(true));
    }

    @Test
    void updateAndGetStore() throws Exception {
        Long campus = seed.storeId(SeedData.CAMPUS_STORE_CODE);
        mockMvc.perform(put(STORES + "/{id}", campus).with(AuthSupport.asAdmin(1L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"BW-CAMPUS\",\"name\":\"Campus 2\",\"description\":\"d\",\"active\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
        mockMvc.perform(get(STORES + "/{id}", campus).with(AuthSupport.asAdmin(1L)))
                .andExpect(jsonPath("$.name").value("Campus 2"));
        // code taken by another store
        mockMvc.perform(put(STORES + "/{id}", campus).with(AuthSupport.asAdmin(1L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"BW-ONLINE\",\"name\":\"x1\"}"))
                .andExpect(status().isConflict());
        mockMvc.perform(get(STORES + "/999999").with(AuthSupport.asAdmin(1L)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        mockMvc.perform(put(STORES + "/999999").with(AuthSupport.asAdmin(1L))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"BW-ZZ\",\"name\":\"x1\"}"))
                .andExpect(status().isNotFound());
    }

    // ---------------------------------------------------------------- policy

    @Test
    void policyUpdateChangesThePublicPolicy() throws Exception {
        Long online = seed.storeId(SeedData.DEFAULT_STORE_CODE);
        String body = """
                {"cancellationWindowHours":24,"returnWindowDays":10,"freeDeliveryThreshold":599,"taxRatePercent":12.5,
                 "localDeliveryCharge":25,"regionalDeliveryCharge":45.5,"nationalDeliveryCharge":90,
                 "warehousePincode":"110001","pointsEarnPer100":2,"pointValue":0.5,"maxPointsRedeemPercent":30,
                 "welcomeBonusPoints":75,"maxQtyPerItem":5}
                """;
        mockMvc.perform(put(STORES + "/{id}/policy", online).with(AuthSupport.asAdmin(1L))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cancellationWindowHours").value(24))
                .andExpect(jsonPath("$.taxRatePercent").value(12.5));
        mockMvc.perform(get("/api/v1/store/policy"))
                .andExpect(jsonPath("$.cancellationWindowHours").value(24))
                .andExpect(jsonPath("$.returnWindowDays").value(10))
                .andExpect(jsonPath("$.freeDeliveryThreshold").value(599.0))
                .andExpect(jsonPath("$.regionalDeliveryCharge").value(45.5))
                .andExpect(jsonPath("$.warehousePincode").value("110001"))
                .andExpect(jsonPath("$.pointValue").value(0.5))
                .andExpect(jsonPath("$.maxQtyPerItem").value(5));
        mockMvc.perform(get(STORES + "/{id}/policy", online).with(AuthSupport.asAdmin(1L)))
                .andExpect(jsonPath("$.welcomeBonusPoints").value(75));
    }

    @Test
    void invalidPolicyIs400AndUnknownStoreIs404() throws Exception {
        Long online = seed.storeId(SeedData.DEFAULT_STORE_CODE);
        String bad = """
                {"cancellationWindowHours":-1,"returnWindowDays":7,"freeDeliveryThreshold":499,"taxRatePercent":101,
                 "localDeliveryCharge":30,"regionalDeliveryCharge":50,"nationalDeliveryCharge":80,
                 "warehousePincode":"012345","pointsEarnPer100":1,"pointValue":1,"maxPointsRedeemPercent":20,
                 "welcomeBonusPoints":50,"maxQtyPerItem":10}
                """;
        mockMvc.perform(put(STORES + "/{id}/policy", online).with(AuthSupport.asAdmin(1L))
                        .contentType(MediaType.APPLICATION_JSON).content(bad))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors", hasSize(3)));
        mockMvc.perform(put(STORES + "/{id}/policy", online).with(AuthSupport.asAdmin(1L))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get(STORES + "/999999/policy").with(AuthSupport.asAdmin(1L)))
                .andExpect(status().isNotFound());
    }

    // ---------------------------------------------------------------- catalogs

    @Test
    void catalogLifecycle() throws Exception {
        Long online = seed.storeId(SeedData.DEFAULT_STORE_CODE);
        mockMvc.perform(get(STORES + "/{id}/catalogs", online).with(AuthSupport.asAdmin(1L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[?(@.slug == 'main-catalogue')].bookCount").value(24))
                .andExpect(jsonPath("$[?(@.slug == 'members-exclusives')].visibility").value("MEMBERS_ONLY"));

        // create with generated slug
        String created = mockMvc.perform(post(STORES + "/{id}/catalogs", online).with(AuthSupport.asAdmin(1L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Festive Picks\",\"description\":\"Diwali\",\"visibility\":\"PUBLIC\"}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", containsString("/api/v1/admin/catalogs/")))
                .andExpect(jsonPath("$.slug").value("festive-picks"))
                .andExpect(jsonPath("$.storeId").value(online))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.bookCount").value(0))
                .andReturn().getResponse().getContentAsString();
        Number catalogId = JsonPath.read(created, "$.id");

        // duplicate slug
        mockMvc.perform(post(STORES + "/{id}/catalogs", online).with(AuthSupport.asAdmin(1L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Other\",\"slug\":\"festive-picks\",\"visibility\":\"PUBLIC\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SLUG_ALREADY_EXISTS"));

        // update
        mockMvc.perform(put("/api/v1/admin/catalogs/{id}", catalogId).with(AuthSupport.asAdmin(1L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Festive Picks 2\",\"visibility\":\"MEMBERS_ONLY\",\"active\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Festive Picks 2"))
                .andExpect(jsonPath("$.slug").value("festive-picks"))
                .andExpect(jsonPath("$.visibility").value("MEMBERS_ONLY"))
                .andExpect(jsonPath("$.active").value(false));
        // slug taken by another catalog
        mockMvc.perform(put("/api/v1/admin/catalogs/{id}", catalogId).with(AuthSupport.asAdmin(1L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"x\",\"slug\":\"main-catalogue\",\"visibility\":\"PUBLIC\"}"))
                .andExpect(status().isConflict());
        // missing visibility
        mockMvc.perform(put("/api/v1/admin/catalogs/{id}", catalogId).with(AuthSupport.asAdmin(1L))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"x\"}"))
                .andExpect(status().isBadRequest());

        // delete empty catalog, then 404
        mockMvc.perform(delete("/api/v1/admin/catalogs/{id}", catalogId).with(AuthSupport.asAdmin(1L)))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/v1/admin/catalogs/{id}", catalogId).with(AuthSupport.asAdmin(1L)))
                .andExpect(status().isNotFound());
    }

    @Test
    void deletingNonEmptyCatalogIs409() throws Exception {
        mockMvc.perform(delete("/api/v1/admin/catalogs/{id}", seed.catalogId(SeedData.MAIN_CATALOG_SLUG))
                        .with(AuthSupport.asAdmin(1L)))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("CATALOG_NOT_EMPTY"));
    }

    @Test
    void catalogsOfUnknownStoreAre404() throws Exception {
        mockMvc.perform(get(STORES + "/999999/catalogs").with(AuthSupport.asAdmin(1L)))
                .andExpect(status().isNotFound());
        mockMvc.perform(post(STORES + "/999999/catalogs").with(AuthSupport.asAdmin(1L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"x\",\"visibility\":\"PUBLIC\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(put("/api/v1/admin/catalogs/999999").with(AuthSupport.asAdmin(1L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"x\",\"visibility\":\"PUBLIC\"}"))
                .andExpect(status().isNotFound());
    }
}
