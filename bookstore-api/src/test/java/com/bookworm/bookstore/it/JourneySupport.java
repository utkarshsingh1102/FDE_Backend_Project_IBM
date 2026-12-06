package com.bookworm.bookstore.it;

import com.bookworm.bookstore.support.MutableClock;
import com.bookworm.bookstore.support.SeedData;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

/**
 * Base class of the journey tests: drives the real endpoints through MockMvc with real JWTs (register / login via
 * {@code /auth}) and reads the database with plain JDBC for side-effect assertions (no persistence-context caching).
 * Nothing here is transactional: every request commits, exactly like the running application.
 */
abstract class JourneySupport {

    static final String API = "/api/v1";
    static final String PASSWORD = "Journey1pass";
    static final String GOOD_CARD = """
            {"card":{"cardNumber":"4111111111111111","nameOnCard":"Journey Tester","expiry":"08/2029","cvv":"123"}}""";
    static final String DECLINED_CARD = """
            {"card":{"cardNumber":"4000000000000002","nameOnCard":"Journey Tester","expiry":"08/2029","cvv":"123"}}""";

    @Autowired
    MockMvc mockMvc;
    @Autowired
    MutableClock clock;
    @Autowired
    JdbcTemplate jdbc;

    @AfterEach
    void resetClock() {
        clock.reset();
    }

    // ------------------------------------------------------------------ HTTP

    /** A response: status, body, headers. */
    record Resp(int status, String body, String contentType, String location) {

        Resp expect(int expected) {
            assertThat(status).as("HTTP status, body: %s", body).isEqualTo(expected);
            return this;
        }

        /** Expects a problem+json error with the given status and {@code code}. */
        Resp expectProblem(int expected, String code) {
            expect(expected);
            assertThat(contentType).startsWith("application/problem+json");
            assertThat(str("$.code")).isEqualTo(code);
            return this;
        }

        <T> T read(String path) {
            return JsonPath.read(body, path);
        }

        String str(String path) {
            Object v = read(path);
            return v == null ? null : v.toString();
        }

        long id(String path) {
            return ((Number) read(path)).longValue();
        }

        int integer(String path) {
            return ((Number) read(path)).intValue();
        }

        BigDecimal money(String path) {
            Object v = read(path);
            return v == null ? null : new BigDecimal(v.toString());
        }

        boolean bool(String path) {
            return Boolean.TRUE.equals(read(path));
        }
    }

    Resp call(String method, String path, String body, String token) throws Exception {
        MockHttpServletRequestBuilder builder = request(org.springframework.http.HttpMethod.valueOf(method), API + path)
                .accept(MediaType.APPLICATION_JSON, MediaType.APPLICATION_PROBLEM_JSON);
        if (body != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        if (token != null) {
            builder.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        MvcResult r = mockMvc.perform(builder).andReturn();
        return new Resp(r.getResponse().getStatus(), r.getResponse().getContentAsString(),
                r.getResponse().getContentType(), r.getResponse().getHeader(HttpHeaders.LOCATION));
    }

    Resp get(String path, String token) throws Exception {
        return call("GET", path, null, token);
    }

    Resp guestGet(String path) throws Exception {
        return call("GET", path, null, null);
    }

    Resp post(String path, String body, String token) throws Exception {
        return call("POST", path, body, token);
    }

    Resp put(String path, String body, String token) throws Exception {
        return call("PUT", path, body, token);
    }

    Resp patch(String path, String body, String token) throws Exception {
        return call("PATCH", path, body, token);
    }

    Resp delete(String path, String token) throws Exception {
        return call("DELETE", path, null, token);
    }

    // ------------------------------------------------------------------ actors

    record Customer(long id, String email, String token) {
    }

    Customer register() throws Exception {
        String email = "journey-" + UUID.randomUUID() + "@example.com";
        Resp r = post("/auth/register", """
                {"email":"%s","password":"%s","firstName":"Journey","lastName":"Tester"}""".formatted(email, PASSWORD),
                null).expect(201);
        assertThat(r.str("$.user.role")).isEqualTo("CUSTOMER");
        return new Customer(r.id("$.user.id"), email, r.str("$.accessToken"));
    }

    Customer login(String email, String password) throws Exception {
        Resp r = post("/auth/login", """
                {"email":"%s","password":"%s"}""".formatted(email, password), null).expect(200);
        return new Customer(r.id("$.user.id"), email, r.str("$.accessToken"));
    }

    /** Tokens live 60 minutes (clock-based): journeys that move the clock log in again, like a real client. */
    Customer relogin(Customer c) throws Exception {
        return login(c.email(), PASSWORD);
    }

    String adminToken() throws Exception {
        return login(SeedData.ADMIN_EMAIL, SeedData.ADMIN_PASSWORD).token();
    }

    // ------------------------------------------------------------------ shopping steps

    long address(Customer c, String pincode, String city) throws Exception {
        return post("/addresses", """
                {"firstName":"Journey","lastName":"Tester","line1":"%s Main Road","city":"%s","state":"State",
                 "pincode":"%s","country":"India","phone":"9876543210"}""".formatted(pincode, city, pincode),
                c.token()).expect(201).id("$.id");
    }

    void addToCart(Customer c, long bookId, int quantity) throws Exception {
        post("/cart/items", "{\"bookId\":%d,\"quantity\":%d}".formatted(bookId, quantity), c.token()).expect(200);
    }

    static String checkout(long addressId, String coupon, int points) {
        return "{\"addressId\":%d,\"couponCode\":%s,\"redeemPoints\":%d}"
                .formatted(addressId, coupon == null ? "null" : "\"" + coupon + "\"", points);
    }

    Resp placeOrder(Customer c, long addressId, String coupon, int points) throws Exception {
        Resp r = post("/orders", checkout(addressId, coupon, points), c.token()).expect(201);
        assertThat(r.location()).endsWith("/api/v1/orders/" + r.id("$.id"));
        assertThat(r.str("$.status")).isEqualTo("PENDING_PAYMENT");
        return r;
    }

    long initiatePayment(Customer c, long orderId, String method) throws Exception {
        Resp r = post("/payments", "{\"orderId\":%d,\"method\":\"%s\"}".formatted(orderId, method), c.token())
                .expect(201);
        assertThat(r.str("$.status")).isEqualTo("INITIATED");
        return r.id("$.id");
    }

    Resp completePayment(Customer c, long paymentId, String body) throws Exception {
        return post("/payments/" + paymentId + "/complete", body, c.token()).expect(200);
    }

    /** Pays the order with the good test card and asserts the order is CONFIRMED. */
    Resp payByCard(Customer c, long orderId) throws Exception {
        Resp paid = completePayment(c, initiatePayment(c, orderId, "CREDIT_CARD"), GOOD_CARD);
        assertThat(paid.str("$.status")).isEqualTo("SUCCESS");
        assertThat(order(c, orderId).str("$.status")).isEqualTo("CONFIRMED");
        return paid;
    }

    /** The 01 §5 worked example: Joy (149) + The Art of Focus (399) to 560034, WELCOME100, 50 points → 417.90. */
    record HappyOrder(long orderId, String orderNumber, long addressId, long joyId, long focusId) {
    }

    HappyOrder placeHappyOrder(Customer c) throws Exception {
        long joy = bookId(SeedData.JOY_OF_MINIMALISM_SLUG);
        long focus = bookId(SeedData.ART_OF_FOCUS_SLUG);
        long addressId = address(c, "560034", "Bengaluru");
        addToCart(c, joy, 1);
        addToCart(c, focus, 1);
        Resp order = placeOrder(c, addressId, SeedData.COUPON_WELCOME100, 50);
        assertThat(order.money("$.priceSummary.totalAmount")).isEqualByComparingTo("417.90");
        return new HappyOrder(order.id("$.id"), order.str("$.orderNumber"), addressId, joy, focus);
    }

    Resp order(Customer c, long orderId) throws Exception {
        return get("/orders/" + orderId, c.token()).expect(200);
    }

    Resp adminStatus(String adminToken, long orderId, String status) throws Exception {
        return patch("/admin/orders/" + orderId + "/status", "{\"status\":\"%s\"}".formatted(status), adminToken);
    }

    Resp wallet(Customer c) throws Exception {
        return get("/wallet", c.token()).expect(200);
    }

    Resp shipments(Customer c, long orderId) throws Exception {
        return get("/orders/" + orderId + "/shipments", c.token()).expect(200);
    }

    // ------------------------------------------------------------------ database reads

    long bookId(String slug) {
        return jdbc.queryForObject("select id from books where slug = ?", Long.class, slug);
    }

    int stock(long bookId) {
        return jdbc.queryForObject("select stock_quantity from books where id = ?", Integer.class, bookId);
    }

    int copiesSold(long bookId) {
        return jdbc.queryForObject("select copies_sold from books where id = ?", Integer.class, bookId);
    }

    int couponUsedCount(String code) {
        return jdbc.queryForObject("select used_count from coupons where code = ?", Integer.class, code);
    }

    int redemptions(long orderId) {
        return jdbc.queryForObject("select count(*) from coupon_redemptions where order_id = ?", Integer.class,
                orderId);
    }

    /** "TYPE:points" of the user's gift-point ledger, oldest first. */
    List<String> pointLedger(long userId) {
        return jdbc.queryForList("select g.txn_type || ':' || g.points from gift_point_transactions g "
                + "join wallets w on w.id = g.wallet_id where w.user_id = ? order by g.id", String.class, userId);
    }

    List<Map<String, Object>> rows(String sql, Object... args) {
        return jdbc.queryForList(sql, args);
    }

    static BigDecimal money(String value) {
        return new BigDecimal(value);
    }
}
