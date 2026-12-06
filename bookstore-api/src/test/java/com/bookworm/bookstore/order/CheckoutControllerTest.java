package com.bookworm.bookstore.order;

import com.bookworm.bookstore.common.events.OrderPlacedEvent;
import com.bookworm.bookstore.coupon.domain.Coupon;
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
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;

import static com.bookworm.bookstore.support.AuthSupport.asCustomer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** IT-ORD-01: checkout preview, place order (incl. the 01 §5 worked example end-to-end), history and detail. */
@IntegrationTest
@Transactional
@RecordApplicationEvents
class CheckoutControllerTest {

    @Autowired MockMvc mockMvc;
    @Autowired ShopFixtures fixtures;
    @Autowired MutableClock clock;
    @Autowired CouponRedemptionRepository redemptionRepository;
    @Autowired ApplicationEvents events;

    Long userId;
    Long localAddress;
    Long joy;
    Long focus;

    @BeforeEach
    void setUp() {
        userId = fixtures.newCustomer(50);
        localAddress = fixtures.address(userId, "560034");
        joy = fixtures.bookId(SeedData.JOY_OF_MINIMALISM_SLUG);
        focus = fixtures.bookId(SeedData.ART_OF_FOCUS_SLUG);
    }

    @AfterEach
    void resetClock() {
        clock.reset();
    }

    private void addToCart(Long bookId) throws Exception {
        mockMvc.perform(post("/api/v1/cart/items").with(asCustomer(userId))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"bookId\":" + bookId + "}"))
                .andExpect(status().isOk());
    }

    private ResultActions checkout(String path, String body) throws Exception {
        return mockMvc.perform(post(path).with(asCustomer(userId))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private String workedExampleBody() {
        return "{\"addressId\":" + localAddress + ",\"couponCode\":\"WELCOME100\",\"redeemPoints\":50}";
    }

    @Test
    void previewMatchesWorkedExampleWithoutSideEffects() throws Exception {
        addToCart(joy);
        addToCart(focus);
        int joyStock = fixtures.stock(joy);
        checkout("/api/v1/checkout/preview", workedExampleBody())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(2)))
                .andExpect(jsonPath("$.priceSummary.subtotal").value(548.00))
                .andExpect(jsonPath("$.priceSummary.couponCode").value("WELCOME100"))
                .andExpect(jsonPath("$.priceSummary.couponDiscount").value(100.00))
                .andExpect(jsonPath("$.priceSummary.pointsRedeemed").value(50))
                .andExpect(jsonPath("$.priceSummary.pointsDiscount").value(50.00))
                .andExpect(jsonPath("$.priceSummary.taxableAmount").value(398.00))
                .andExpect(jsonPath("$.priceSummary.taxAmount").value(19.90))
                .andExpect(jsonPath("$.priceSummary.deliveryCharge").value(0.00))
                .andExpect(jsonPath("$.priceSummary.totalAmount").value(417.90))
                .andExpect(jsonPath("$.priceSummary.pointsToEarn").value(4))
                .andExpect(jsonPath("$.shippingZone").value("LOCAL"))
                .andExpect(jsonPath("$.estimatedDeliveryDate").value("2026-12-10"))
                .andExpect(jsonPath("$.availablePoints").value(50))
                .andExpect(jsonPath("$.maxRedeemablePoints").value(50))
                .andExpect(jsonPath("$.shippingAddress.pincode").value("560034"))
                .andExpect(jsonPath("$.shippingAddress.phone").value("+919876500000"));
        assertThat(fixtures.stock(joy)).isEqualTo(joyStock);
        assertThat(events.stream(OrderPlacedEvent.class)).isEmpty();
        mockMvc.perform(get("/api/v1/cart/count").with(asCustomer(userId)))
                .andExpect(jsonPath("$.totalQuantity").value(2));
    }

    @Test
    void placeOrderWorkedExampleEndToEnd() throws Exception {
        addToCart(joy);
        addToCart(focus);
        int joyStock = fixtures.stock(joy);
        int focusStock = fixtures.stock(focus);
        int welcomeUsed = fixtures.coupon(SeedData.COUPON_WELCOME100).getUsedCount();

        String json = checkout("/api/v1/orders", workedExampleBody())
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", matchesPattern("http://localhost/api/v1/orders/\\d+")))
                .andExpect(jsonPath("$.status").value("PENDING_PAYMENT"))
                .andExpect(jsonPath("$.orderNumber", matchesPattern("BW-20261207-[A-Z0-9]{6}")))
                .andExpect(jsonPath("$.userId").value(userId))
                .andExpect(jsonPath("$.items", hasSize(2)))
                .andExpect(jsonPath("$.items[0].bookId").value(joy))
                .andExpect(jsonPath("$.items[0].title").value("Joy of Minimalism"))
                .andExpect(jsonPath("$.items[0].unitPrice").value(149.00))
                .andExpect(jsonPath("$.items[1].title").value("The Art of Focus"))
                .andExpect(jsonPath("$.priceSummary.subtotal").value(548.00))
                .andExpect(jsonPath("$.priceSummary.couponDiscount").value(100.00))
                .andExpect(jsonPath("$.priceSummary.pointsDiscount").value(50.00))
                .andExpect(jsonPath("$.priceSummary.taxAmount").value(19.90))
                .andExpect(jsonPath("$.priceSummary.totalAmount").value(417.90))
                .andExpect(jsonPath("$.priceSummary.pointsToEarn").value(4))
                .andExpect(jsonPath("$.pointsEarned").value(0))
                .andExpect(jsonPath("$.shippingZone").value("LOCAL"))
                .andExpect(jsonPath("$.estimatedDeliveryDate").value("2026-12-10"))
                .andExpect(jsonPath("$.placedAt").value("2026-12-07T04:30:00Z"))
                .andExpect(jsonPath("$.canCancel").value(true))
                .andExpect(jsonPath("$.cancelDeadline").value("2026-12-09T04:30:00Z"))
                .andExpect(jsonPath("$.canReturn").value(false))
                .andExpect(jsonPath("$.paymentStatus").doesNotExist())
                .andExpect(jsonPath("$.statusHistory", hasSize(1)))
                .andExpect(jsonPath("$.statusHistory[0].toStatus").value("PENDING_PAYMENT"))
                .andExpect(jsonPath("$.statusHistory[0].note").value("Order placed"))
                .andReturn().getResponse().getContentAsString();
        Long orderId = ((Number) JsonPath.read(json, "$.id")).longValue();

        // event published with the coupon and points
        List<OrderPlacedEvent> placed = events.stream(OrderPlacedEvent.class).toList();
        assertThat(placed).hasSize(1);
        Coupon welcome = fixtures.coupon(SeedData.COUPON_WELCOME100);
        assertThat(placed.get(0).orderId()).isEqualTo(orderId);
        assertThat(placed.get(0).userId()).isEqualTo(userId);
        assertThat(placed.get(0).couponId()).isEqualTo(welcome.getId());
        assertThat(placed.get(0).couponDiscount()).isEqualByComparingTo(new BigDecimal("100.00"));
        assertThat(placed.get(0).pointsRedeemed()).isEqualTo(50);

        // stock reserved
        assertThat(fixtures.stock(joy)).isEqualTo(joyStock - 1);
        assertThat(fixtures.stock(focus)).isEqualTo(focusStock - 1);
        // WP5 listeners: cart emptied, coupon redeemed
        mockMvc.perform(get("/api/v1/cart/count").with(asCustomer(userId)))
                .andExpect(jsonPath("$.totalQuantity").value(0));
        assertThat(welcome.getUsedCount()).isEqualTo(welcomeUsed + 1);
        assertThat(redemptionRepository.findByOrderId(orderId)).isPresent();
        // WELCOME100 is once per user → now exhausted for this user
        addToCart(joy);
        addToCart(focus);
        mockMvc.perform(post("/api/v1/coupons/validate").with(asCustomer(userId))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"WELCOME100\"}"))
                .andExpect(jsonPath("$.reasonCode").value("COUPON_USAGE_EXCEEDED"));

        mockMvc.perform(get("/api/v1/orders/" + orderId).with(asCustomer(userId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.priceSummary.totalAmount").value(417.90));
    }

    @Test
    void emptyCartIs422() throws Exception {
        checkout("/api/v1/orders", "{\"addressId\":" + localAddress + "}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("CART_EMPTY"));
        checkout("/api/v1/checkout/preview", "{\"addressId\":" + localAddress + "}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("CART_EMPTY"));
    }

    @Test
    void foreignAddressIs404() throws Exception {
        addToCart(joy);
        Long other = fixtures.newCustomer(0);
        Long foreignAddress = fixtures.address(other, "560001");
        checkout("/api/v1/orders", "{\"addressId\":" + foreignAddress + "}")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void couponBelowMinimumIs422() throws Exception {
        addToCart(joy);
        checkout("/api/v1/orders", "{\"addressId\":" + localAddress + ",\"couponCode\":\"WELCOME100\"}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("COUPON_MIN_ORDER_NOT_MET"));
        checkout("/api/v1/orders", "{\"addressId\":" + localAddress + ",\"couponCode\":\"NOPE1234\"}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("COUPON_INVALID"));
    }

    @Test
    void redeemOverLimitIs422() throws Exception {
        addToCart(joy);   // 149 → max floor(149 × 20%) = 29
        checkout("/api/v1/orders", "{\"addressId\":" + localAddress + ",\"redeemPoints\":30}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("POINTS_REDEEM_LIMIT_EXCEEDED"));
        Long poor = fixtures.newCustomer(5);
        Long poorAddress = fixtures.address(poor, "560034");
        mockMvc.perform(post("/api/v1/cart/items").with(asCustomer(poor))
                .contentType(MediaType.APPLICATION_JSON).content("{\"bookId\":" + joy + "}"));
        mockMvc.perform(post("/api/v1/checkout/preview").with(asCustomer(poor))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"addressId\":" + poorAddress + ",\"redeemPoints\":10}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("POINTS_INSUFFICIENT"));
    }

    @Test
    void validation() throws Exception {
        checkout("/api/v1/orders", "{}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value("addressId"));
        checkout("/api/v1/orders", "{\"addressId\":" + localAddress + ",\"redeemPoints\":-1}")
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/orders").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"addressId\":1}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void inactiveBookInCartIsOutOfStock() throws Exception {
        addToCart(joy);
        fixtures.setActive(joy, false);
        checkout("/api/v1/orders", "{\"addressId\":" + localAddress + "}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("OUT_OF_STOCK"))
                .andExpect(jsonPath("$.detail").value("Joy of Minimalism is no longer available"));
    }

    @Test
    void ebookOnlyOrderIsDigital() throws Exception {
        addToCart(fixtures.bookId(SeedData.VANISHING_HOUSE_SLUG));
        checkout("/api/v1/orders", "{\"addressId\":" + localAddress + "}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.shippingZone").value("DIGITAL"))
                .andExpect(jsonPath("$.estimatedDeliveryDate").value("2026-12-07"))
                .andExpect(jsonPath("$.priceSummary.totalAmount").value(103.95));
    }

    @Test
    void historyNewestFirstWithStatusFilterAndOwnership() throws Exception {
        addToCart(joy);
        String first = checkout("/api/v1/orders", "{\"addressId\":" + localAddress + "}")
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        clock.advance(Duration.ofMinutes(5));
        addToCart(focus);
        String second = checkout("/api/v1/orders", "{\"addressId\":" + localAddress + "}")
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        int firstId = JsonPath.read(first, "$.id");
        int secondId = JsonPath.read(second, "$.id");

        mockMvc.perform(get("/api/v1/orders").with(asCustomer(userId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].id", contains(secondId, firstId)))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.content[0].items[0].title").value("The Art of Focus"))
                .andExpect(jsonPath("$.content[0].canCancel").value(true))
                .andExpect(jsonPath("$.content[0].itemCount").value(1));
        mockMvc.perform(get("/api/v1/orders?status=DELIVERED").with(asCustomer(userId)))
                .andExpect(jsonPath("$.totalElements").value(0));
        mockMvc.perform(get("/api/v1/orders?status=PENDING_PAYMENT&size=1").with(asCustomer(userId)))
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.totalPages").value(2));

        Long other = fixtures.newCustomer(0);
        mockMvc.perform(get("/api/v1/orders/" + firstId).with(asCustomer(other)))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }
}
