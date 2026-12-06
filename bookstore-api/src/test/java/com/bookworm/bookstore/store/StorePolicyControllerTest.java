package com.bookworm.bookstore.store;

import com.bookworm.bookstore.catalog.SeedLookup;
import com.bookworm.bookstore.support.IntegrationTest;
import com.bookworm.bookstore.support.SeedData;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Public {@code GET /store/policy} (part of IT-STO-01). */
@IntegrationTest
class StorePolicyControllerTest {

    @Autowired MockMvc mockMvc;
    @Autowired SeedLookup seed;

    @Test
    void publicPolicyOfDefaultStore() throws Exception {
        mockMvc.perform(get("/api/v1/store/policy"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.storeId").value(seed.storeId(SeedData.DEFAULT_STORE_CODE)))
                .andExpect(jsonPath("$.cancellationWindowHours").value(48))
                .andExpect(jsonPath("$.returnWindowDays").value(7))
                .andExpect(jsonPath("$.freeDeliveryThreshold").value(499.0))
                .andExpect(jsonPath("$.taxRatePercent").value(5.0))
                .andExpect(jsonPath("$.localDeliveryCharge").value(30.0))
                .andExpect(jsonPath("$.regionalDeliveryCharge").value(50.0))
                .andExpect(jsonPath("$.nationalDeliveryCharge").value(80.0))
                .andExpect(jsonPath("$.warehousePincode").value("560001"))
                .andExpect(jsonPath("$.pointsEarnPer100").value(1))
                .andExpect(jsonPath("$.pointValue").value(1.0))
                .andExpect(jsonPath("$.maxPointsRedeemPercent").value(20))
                .andExpect(jsonPath("$.welcomeBonusPoints").value(50))
                .andExpect(jsonPath("$.maxQtyPerItem").value(10))
                .andExpect(jsonPath("$.updatedAt").exists());
    }
}
