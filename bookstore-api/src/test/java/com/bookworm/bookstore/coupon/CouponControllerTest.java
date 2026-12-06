package com.bookworm.bookstore.coupon;

import com.bookworm.bookstore.order.ShopFixtures;
import com.bookworm.bookstore.support.IntegrationTest;
import com.bookworm.bookstore.support.SeedData;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import static com.bookworm.bookstore.support.AuthSupport.asAdmin;
import static com.bookworm.bookstore.support.AuthSupport.asCustomer;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** IT-CPN-01: public list, validate against the cart, admin CRUD. */
@IntegrationTest
@Transactional
class CouponControllerTest {

    private static final String NEW_COUPON = """
            {"code":"%s","description":"15%% off up to Rs 200","discountType":"%s","discountValue":%s,
             "maxDiscount":200,"minOrderAmount":399,"validFrom":"2026-10-20T00:00:00Z",
             "validTo":"%s","usageLimit":1000,"perUserLimit":1,"active":true}
            """;

    @Autowired MockMvc mockMvc;
    @Autowired ShopFixtures fixtures;

    Long userId;
    Long adminId;

    @BeforeEach
    void setUp() {
        userId = fixtures.newCustomer(0);
        adminId = fixtures.userId(SeedData.ADMIN_EMAIL);
    }

    private void addToCart(String slug) throws Exception {
        mockMvc.perform(post("/api/v1/cart/items").with(asCustomer(userId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookId\":" + fixtures.bookId(slug) + "}"))
                .andExpect(status().isOk());
    }

    private ResultActions validate(String code) throws Exception {
        return mockMvc.perform(post("/api/v1/coupons/validate").with(asCustomer(userId))
                .contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"" + code + "\"}"));
    }

    @Test
    void publicListExcludesExpiredAndNeedsNoToken() throws Exception {
        mockMvc.perform(get("/api/v1/coupons"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].code", hasItems("WELCOME100", "READ10", "BOOKWORM20")))
                .andExpect(jsonPath("$[*].code", not(hasItem("EXPIRED50"))))
                .andExpect(jsonPath("$[0].discountType").exists())
                .andExpect(jsonPath("$[0].validTo").exists())
                .andExpect(jsonPath("$[0].id").doesNotExist());
    }

    @Test
    void welcome100ValidOnAcceptanceCart() throws Exception {
        addToCart(SeedData.JOY_OF_MINIMALISM_SLUG);
        addToCart(SeedData.ART_OF_FOCUS_SLUG);
        validate("welcome100")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("WELCOME100"))
                .andExpect(jsonPath("$.valid").value(true))
                .andExpect(jsonPath("$.discountAmount").value(100.00))
                .andExpect(jsonPath("$.cartSubtotal").value(548.00))
                .andExpect(jsonPath("$.message").value("Coupon applied - you save Rs 100.00"))
                .andExpect(jsonPath("$.reasonCode").doesNotExist());
    }

    @Test
    void minOrderNotMetWithOnlyJoy() throws Exception {
        addToCart(SeedData.JOY_OF_MINIMALISM_SLUG);
        validate("WELCOME100")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(false))
                .andExpect(jsonPath("$.discountAmount").value(0.00))
                .andExpect(jsonPath("$.cartSubtotal").value(149.00))
                .andExpect(jsonPath("$.reasonCode").value("COUPON_MIN_ORDER_NOT_MET"))
                .andExpect(jsonPath("$.message").value("Add items worth Rs 350.00 more to use this coupon"));
    }

    @Test
    void expiredUnknownAndEmptyCart() throws Exception {
        validate("WELCOME100").andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(false))
                .andExpect(jsonPath("$.reasonCode").value("CART_EMPTY"));
        addToCart(SeedData.JOY_OF_MINIMALISM_SLUG);
        validate("EXPIRED50").andExpect(jsonPath("$.reasonCode").value("COUPON_EXPIRED"));
        validate("NOSUCHCODE").andExpect(jsonPath("$.valid").value(false))
                .andExpect(jsonPath("$.reasonCode").value("COUPON_INVALID"));
        validate("READ10").andExpect(jsonPath("$.valid").value(false))
                .andExpect(jsonPath("$.reasonCode").value("COUPON_MIN_ORDER_NOT_MET"));
    }

    @Test
    void percentCouponDiscount() throws Exception {
        addToCart(SeedData.ART_OF_FOCUS_SLUG);
        validate("READ10").andExpect(jsonPath("$.valid").value(true))
                .andExpect(jsonPath("$.discountAmount").value(39.90));
    }

    @Test
    void validateRequiresAuthAndCode() throws Exception {
        mockMvc.perform(post("/api/v1/coupons/validate").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"WELCOME100\"}"))
                .andExpect(status().isUnauthorized());
        validate("").andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value("code"));
    }

    // ------------------------------------------------------------------ admin

    @Test
    void adminCrud() throws Exception {
        String body = NEW_COUPON.formatted("diwali15", "PERCENT", "15", "2026-12-31T00:00:00Z");
        String created = mockMvc.perform(post("/api/v1/admin/coupons").with(asAdmin(adminId))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", startsWith("http://localhost/api/v1/admin/coupons/")))
                .andExpect(jsonPath("$.code").value("DIWALI15"))
                .andExpect(jsonPath("$.usedCount").value(0))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.discountValue").value(15.00))
                .andReturn().getResponse().getContentAsString();
        Number id = JsonPath.read(created, "$.id");

        mockMvc.perform(get("/api/v1/admin/coupons").with(asAdmin(adminId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].code", hasItems("DIWALI15", "EXPIRED50")));
        mockMvc.perform(get("/api/v1/admin/coupons/" + id).with(asAdmin(adminId)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.validFrom").value("2026-10-20T00:00:00Z"));

        // duplicate (case-insensitive)
        mockMvc.perform(post("/api/v1/admin/coupons").with(asAdmin(adminId))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("COUPON_CODE_EXISTS"));

        // update
        mockMvc.perform(put("/api/v1/admin/coupons/" + id).with(asAdmin(adminId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(NEW_COUPON.formatted("DIWALI20", "FLAT", "20", "2026-12-31T00:00:00Z")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("DIWALI20"))
                .andExpect(jsonPath("$.discountType").value("FLAT"));
        mockMvc.perform(put("/api/v1/admin/coupons/" + id).with(asAdmin(adminId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(NEW_COUPON.formatted("WELCOME100", "FLAT", "20", "2026-12-31T00:00:00Z")))
                .andExpect(status().isConflict());

        // delete = deactivate
        mockMvc.perform(delete("/api/v1/admin/coupons/" + id).with(asAdmin(adminId)))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/admin/coupons/" + id).with(asAdmin(adminId)))
                .andExpect(jsonPath("$.active").value(false));
        mockMvc.perform(get("/api/v1/admin/coupons/999999").with(asAdmin(adminId)))
                .andExpect(status().isNotFound());
    }

    @Test
    void adminValidation() throws Exception {
        mockMvc.perform(post("/api/v1/admin/coupons").with(asAdmin(adminId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(NEW_COUPON.formatted("BIGPCT", "PERCENT", "150", "2026-12-31T00:00:00Z")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value("discountValue"));
        mockMvc.perform(post("/api/v1/admin/coupons").with(asAdmin(adminId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(NEW_COUPON.formatted("BACKWARDS", "FLAT", "10", "2026-10-01T00:00:00Z")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("validTo"));
        mockMvc.perform(post("/api/v1/admin/coupons").with(asAdmin(adminId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(NEW_COUPON.formatted("x!", "FLAT", "10", "2026-12-31T00:00:00Z")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("code"));
    }

    @Test
    void customerCannotUseAdminEndpoints() throws Exception {
        mockMvc.perform(get("/api/v1/admin/coupons").with(asCustomer(userId)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }
}
