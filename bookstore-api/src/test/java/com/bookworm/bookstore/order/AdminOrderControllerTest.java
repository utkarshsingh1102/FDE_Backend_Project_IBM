package com.bookworm.bookstore.order;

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
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** IT-ORD-03: admin order list / detail / status transitions. */
@IntegrationTest
@Transactional
class AdminOrderControllerTest {

    @Autowired MockMvc mockMvc;
    @Autowired ShopFixtures fixtures;

    Long userId;
    Long adminId;
    Long joy;

    @BeforeEach
    void setUp() {
        userId = fixtures.newCustomer(0);
        adminId = fixtures.userId(SeedData.ADMIN_EMAIL);
        joy = fixtures.bookId(SeedData.JOY_OF_MINIMALISM_SLUG);
    }

    private Long placeOrder() throws Exception {
        Long address = fixtures.address(userId, "560034");
        mockMvc.perform(post("/api/v1/cart/items").with(asCustomer(userId))
                .contentType(MediaType.APPLICATION_JSON).content("{\"bookId\":" + joy + "}"))
                .andExpect(status().isOk());
        String json = mockMvc.perform(post("/api/v1/orders").with(asCustomer(userId))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"addressId\":" + address + "}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(json, "$.id")).longValue();
    }

    private ResultActions adminStatus(Long orderId, String body) throws Exception {
        return mockMvc.perform(patch("/api/v1/admin/orders/" + orderId + "/status").with(asAdmin(adminId))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    @Test
    void listFiltersByStatusAndUser() throws Exception {
        Long orderId = placeOrder();
        mockMvc.perform(get("/api/v1/admin/orders?status=DELIVERED&size=100").with(asAdmin(adminId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].status", everyItem(is("DELIVERED"))))
                .andExpect(jsonPath("$.content[*].orderNumber", hasItem(SeedData.READER_ORDER_NUMBER)));
        mockMvc.perform(get("/api/v1/admin/orders?userId=" + userId).with(asAdmin(adminId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(orderId))
                .andExpect(jsonPath("$.content[0].userId").value(userId));
        mockMvc.perform(get("/api/v1/admin/orders?userId=" + userId + "&status=CANCELLED").with(asAdmin(adminId)))
                .andExpect(jsonPath("$.totalElements").value(0));
        mockMvc.perform(get("/api/v1/admin/orders/" + orderId).with(asAdmin(adminId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING_PAYMENT"));
        mockMvc.perform(get("/api/v1/admin/orders/999999").with(asAdmin(adminId)))
                .andExpect(status().isNotFound());
    }

    @Test
    void shippedFromPendingIsInvalidTransition() throws Exception {
        Long orderId = placeOrder();
        adminStatus(orderId, "{\"status\":\"SHIPPED\"}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("INVALID_STATUS_TRANSITION"));
    }

    @Test
    void confirmedToDeliveredDirectlyIsInvalidTransition() throws Exception {
        Long orderId = placeOrder();
        fixtures.pay(orderId);
        adminStatus(orderId, "{\"status\":\"DELIVERED\"}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_STATUS_TRANSITION"));
        adminStatus(orderId, "{\"status\":\"SHIPPED\",\"note\":\"Handed over\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SHIPPED"))
                .andExpect(jsonPath("$.shippedAt").exists())
                .andExpect(jsonPath("$.statusHistory[0].note").value("Handed over"));
        adminStatus(orderId, "{\"status\":\"CANCELLED\"}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_STATUS_TRANSITION"));
    }

    @Test
    void adminCancelIgnoresWindowAndRestoresStock() throws Exception {
        Long orderId = placeOrder();
        int stock = fixtures.stock(joy);
        adminStatus(orderId, "{\"status\":\"CANCELLED\",\"note\":\"Customer called\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancellationReason").value("Customer called"));
        assertThat(fixtures.stock(joy)).isEqualTo(stock + 1);
    }

    @Test
    void nonAdminTargetsAre400() throws Exception {
        Long orderId = placeOrder();
        adminStatus(orderId, "{\"status\":\"CONFIRMED\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value("status"));
        adminStatus(orderId, "{\"status\":\"BOGUS\"}").andExpect(status().isBadRequest());
        adminStatus(orderId, "{}").andExpect(status().isBadRequest());
    }

    @Test
    void customerTokenIs403() throws Exception {
        mockMvc.perform(get("/api/v1/admin/orders").with(asCustomer(userId)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(patch("/api/v1/admin/orders/1/status").with(asCustomer(userId))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"SHIPPED\"}"))
                .andExpect(status().isForbidden());
    }
}
