package com.bookworm.bookstore.order;

import com.bookworm.bookstore.coupon.repository.CouponRedemptionRepository;
import com.bookworm.bookstore.support.IntegrationTest;
import com.bookworm.bookstore.support.MutableClock;
import com.bookworm.bookstore.support.SeedData;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;

import static com.bookworm.bookstore.support.AuthSupport.asAdmin;
import static com.bookworm.bookstore.support.AuthSupport.asCustomer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** IT-ORD-02: cancel (48 h window), return (7 day window), address change, confirmation. */
@IntegrationTest
@Transactional
class OrderControllerTest {

    @Autowired MockMvc mockMvc;
    @Autowired ShopFixtures fixtures;
    @Autowired MutableClock clock;
    @Autowired CouponRedemptionRepository redemptionRepository;

    Long userId;
    Long adminId;
    Long localAddress;
    Long joy;
    Long focus;

    @BeforeEach
    void setUp() {
        userId = fixtures.newCustomer(0);
        adminId = fixtures.userId(SeedData.ADMIN_EMAIL);
        localAddress = fixtures.address(userId, "560034");
        joy = fixtures.bookId(SeedData.JOY_OF_MINIMALISM_SLUG);
        focus = fixtures.bookId(SeedData.ART_OF_FOCUS_SLUG);
    }

    @AfterEach
    void resetClock() {
        clock.reset();
    }

    private Long placeOrder(String couponCode, Long... bookIds) throws Exception {
        for (Long bookId : bookIds) {
            mockMvc.perform(post("/api/v1/cart/items").with(asCustomer(userId))
                            .contentType(MediaType.APPLICATION_JSON).content("{\"bookId\":" + bookId + "}"))
                    .andExpect(status().isOk());
        }
        String coupon = couponCode == null ? "" : ",\"couponCode\":\"" + couponCode + "\"";
        String json = mockMvc.perform(post("/api/v1/orders").with(asCustomer(userId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"addressId\":" + localAddress + coupon + "}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(json, "$.id")).longValue();
    }

    private ResultActions cancel(Long orderId) throws Exception {
        return mockMvc.perform(post("/api/v1/orders/" + orderId + "/cancel").with(asCustomer(userId))
                .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Ordered by mistake\"}"));
    }

    private ResultActions adminStatus(Long orderId, String status) throws Exception {
        return mockMvc.perform(patch("/api/v1/admin/orders/" + orderId + "/status").with(asAdmin(adminId))
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"" + status + "\"}"));
    }

    private ResultActions requestReturn(Long orderId) throws Exception {
        return mockMvc.perform(post("/api/v1/orders/" + orderId + "/return").with(asCustomer(userId))
                .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Damaged cover\"}"));
    }

    // ------------------------------------------------------------------ cancel

    @Test
    void cancelPendingOrderRestoresStockAndReleasesCoupon() throws Exception {
        int joyStock = fixtures.stock(joy);
        int focusStock = fixtures.stock(focus);
        int used = fixtures.coupon(SeedData.COUPON_WELCOME100).getUsedCount();
        Long orderId = placeOrder(SeedData.COUPON_WELCOME100, joy, focus);
        assertThat(fixtures.stock(joy)).isEqualTo(joyStock - 1);
        assertThat(fixtures.coupon(SeedData.COUPON_WELCOME100).getUsedCount()).isEqualTo(used + 1);

        cancel(orderId).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancellationReason").value("Ordered by mistake"))
                .andExpect(jsonPath("$.cancelledAt").value("2026-12-07T04:30:00Z"))
                .andExpect(jsonPath("$.canCancel").value(false))
                .andExpect(jsonPath("$.statusHistory", hasSize(2)))
                .andExpect(jsonPath("$.statusHistory[0].fromStatus").value("PENDING_PAYMENT"))
                .andExpect(jsonPath("$.statusHistory[0].toStatus").value("CANCELLED"))
                .andExpect(jsonPath("$.statusHistory[1].toStatus").value("PENDING_PAYMENT"));

        assertThat(fixtures.stock(joy)).isEqualTo(joyStock);
        assertThat(fixtures.stock(focus)).isEqualTo(focusStock);
        assertThat(fixtures.coupon(SeedData.COUPON_WELCOME100).getUsedCount()).isEqualTo(used);
        assertThat(redemptionRepository.findByOrderId(orderId)).isEmpty();

        cancel(orderId).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_ORDER_STATE"));
    }

    @Test
    void cancelAt47HoursIsAllowed() throws Exception {
        Long orderId = placeOrder(null, joy);
        clock.advance(Duration.ofHours(47));
        cancel(orderId).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"));
    }

    @Test
    void cancelAt49HoursIsRejected() throws Exception {
        Long orderId = placeOrder(null, joy);
        int stockAfterPlacement = fixtures.stock(joy);
        clock.advance(Duration.ofHours(49));
        mockMvc.perform(get("/api/v1/orders/" + orderId).with(asCustomer(userId)))
                .andExpect(jsonPath("$.canCancel").value(false));
        cancel(orderId).andExpect(status().isUnprocessableContent())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("CANCELLATION_WINDOW_EXPIRED"));
        assertThat(fixtures.stock(joy)).isEqualTo(stockAfterPlacement);
        mockMvc.perform(get("/api/v1/orders/" + orderId).with(asCustomer(userId)))
                .andExpect(jsonPath("$.status").value("PENDING_PAYMENT"));
    }

    @Test
    void cancelConfirmedOrderReversesCopiesSoldAndBodyIsOptional() throws Exception {
        Long orderId = placeOrder(null, joy);
        int soldBefore = fixtures.copiesSold(joy);
        fixtures.pay(orderId);
        assertThat(fixtures.copiesSold(joy)).isEqualTo(soldBefore + 1);
        mockMvc.perform(post("/api/v1/orders/" + orderId + "/cancel").with(asCustomer(userId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        assertThat(fixtures.copiesSold(joy)).isEqualTo(soldBefore);
    }

    @Test
    void otherUsersOrderIs404() throws Exception {
        Long orderId = placeOrder(null, joy);
        Long other = fixtures.newCustomer(0);
        mockMvc.perform(post("/api/v1/orders/" + orderId + "/cancel").with(asCustomer(other)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/orders/" + orderId + "/confirmation").with(asCustomer(other)))
                .andExpect(status().isNotFound());
    }

    // ------------------------------------------------------------------ confirmation

    @Test
    void confirmationOfUnpaidOrderIs422() throws Exception {
        Long orderId = placeOrder(null, joy);
        mockMvc.perform(get("/api/v1/orders/" + orderId + "/confirmation").with(asCustomer(userId)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_ORDER_STATE"));
    }

    @Test
    void confirmationOfPaidOrder() throws Exception {
        Long orderId = placeOrder(null, joy, focus);
        String txn = fixtures.pay(orderId);
        mockMvc.perform(get("/api/v1/orders/" + orderId).with(asCustomer(userId)))
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.confirmedAt").value("2026-12-07T04:30:00Z"))
                .andExpect(jsonPath("$.pointsEarned").value(5))      // 548 + 27.40 = 575.40 → 5
                .andExpect(jsonPath("$.paymentStatus").exists())
                .andExpect(jsonPath("$.statusHistory[0].note").value("Payment successful"));
        mockMvc.perform(get("/api/v1/orders/" + orderId + "/confirmation").with(asCustomer(userId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderId").value(orderId))
                .andExpect(jsonPath("$.message").value("Your purchase of the following reads is successful"))
                .andExpect(jsonPath("$.items", hasSize(2)))
                .andExpect(jsonPath("$.totalAmount").value(575.40))
                .andExpect(jsonPath("$.paymentMethod").value("UPI"))
                .andExpect(jsonPath("$.transactionRef").value(txn))
                .andExpect(jsonPath("$.estimatedDeliveryDate").value("2026-12-10"))
                .andExpect(jsonPath("$.pointsEarned").value(5));
    }

    // ------------------------------------------------------------------ address change

    @Test
    void changeAddressWhilePendingRepricesDelivery() throws Exception {
        Long orderId = placeOrder(null, joy);   // 149 LOCAL → 30.00, total 186.45
        mockMvc.perform(get("/api/v1/orders/" + orderId).with(asCustomer(userId)))
                .andExpect(jsonPath("$.priceSummary.deliveryCharge").value(30.00))
                .andExpect(jsonPath("$.priceSummary.totalAmount").value(186.45));
        Long mumbai = fixtures.address(userId, "400001");
        mockMvc.perform(patch("/api/v1/orders/" + orderId + "/address").with(asCustomer(userId))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"addressId\":" + mumbai + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.shippingZone").value("NATIONAL"))
                .andExpect(jsonPath("$.shippingAddress.pincode").value("400001"))
                .andExpect(jsonPath("$.priceSummary.deliveryCharge").value(80.00))
                .andExpect(jsonPath("$.priceSummary.taxAmount").value(7.45))
                .andExpect(jsonPath("$.priceSummary.totalAmount").value(236.45))
                .andExpect(jsonPath("$.estimatedDeliveryDate").value("2026-12-11"));
    }

    @Test
    void changeAddressAfterPaymentOnlyWithoutRepricing() throws Exception {
        Long orderId = placeOrder(null, joy);
        Long mumbai = fixtures.address(userId, "400001");
        mockMvc.perform(patch("/api/v1/orders/" + orderId + "/address").with(asCustomer(userId))
                .contentType(MediaType.APPLICATION_JSON).content("{\"addressId\":" + mumbai + "}"))
                .andExpect(status().isOk());
        fixtures.pay(orderId);
        Long delhi = fixtures.address(userId, "110001");   // also NATIONAL → same charge
        mockMvc.perform(patch("/api/v1/orders/" + orderId + "/address").with(asCustomer(userId))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"addressId\":" + delhi + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.shippingAddress.pincode").value("110001"))
                .andExpect(jsonPath("$.priceSummary.deliveryCharge").value(80.00));
        mockMvc.perform(patch("/api/v1/orders/" + orderId + "/address").with(asCustomer(userId))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"addressId\":" + localAddress + "}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("ADDRESS_CHANGE_REPRICES_ORDER"));
        Long other = fixtures.newCustomer(0);
        Long foreign = fixtures.address(other, "110001");
        mockMvc.perform(patch("/api/v1/orders/" + orderId + "/address").with(asCustomer(userId))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"addressId\":" + foreign + "}"))
                .andExpect(status().isNotFound());
        adminStatus(orderId, "SHIPPED").andExpect(status().isOk());
        mockMvc.perform(patch("/api/v1/orders/" + orderId + "/address").with(asCustomer(userId))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"addressId\":" + delhi + "}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_ORDER_STATE"));
    }

    // ------------------------------------------------------------------ return

    @Test
    void returnOnNonDeliveredOrderIs422() throws Exception {
        Long orderId = placeOrder(null, joy);
        requestReturn(orderId).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_ORDER_STATE"));
        mockMvc.perform(post("/api/v1/orders/" + orderId + "/return").with(asCustomer(userId))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("reason"));
    }

    @Test
    void returnWithinSevenDaysOfDelivery() throws Exception {
        Long orderId = placeOrder(null, joy);
        int stockAfterPlacement = fixtures.stock(joy);
        fixtures.pay(orderId);
        adminStatus(orderId, "SHIPPED").andExpect(status().isOk());
        clock.advance(Duration.ofDays(1));
        adminStatus(orderId, "DELIVERED").andExpect(status().isOk())
                .andExpect(jsonPath("$.canReturn").value(true))
                .andExpect(jsonPath("$.returnDeadline").value("2026-12-15T04:30:00Z"));
        clock.advance(Duration.ofDays(7));      // exactly at the deadline
        requestReturn(orderId).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RETURN_REQUESTED"))
                .andExpect(jsonPath("$.returnReason").value("Damaged cover"))
                .andExpect(jsonPath("$.canReturn").value(false));
        requestReturn(orderId).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_ORDER_STATE"));
        adminStatus(orderId, "RETURNED").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RETURNED"))
                .andExpect(jsonPath("$.statusHistory", hasSize(6)));
        assertThat(fixtures.stock(joy)).isEqualTo(stockAfterPlacement + 1);
    }

    @Test
    void returnAfterSevenDaysIsRejected() throws Exception {
        Long orderId = placeOrder(null, joy);
        fixtures.pay(orderId);
        adminStatus(orderId, "SHIPPED").andExpect(status().isOk());
        adminStatus(orderId, "DELIVERED").andExpect(status().isOk());
        clock.advance(Duration.ofDays(7).plusSeconds(1));
        requestReturn(orderId).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("RETURN_WINDOW_EXPIRED"));
    }
}
