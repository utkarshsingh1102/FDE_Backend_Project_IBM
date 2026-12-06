package com.bookworm.bookstore.shipping;

import com.bookworm.bookstore.catalog.domain.Book;
import com.bookworm.bookstore.common.events.OrderStatusChangedEvent;
import com.bookworm.bookstore.common.pricing.PolicyProvider;
import com.bookworm.bookstore.order.domain.Order;
import com.bookworm.bookstore.order.domain.OrderStatus;
import com.bookworm.bookstore.payment.Wp7Fixtures;
import com.bookworm.bookstore.shipping.domain.Shipment;
import com.bookworm.bookstore.shipping.domain.ShipmentStatus;
import com.bookworm.bookstore.shipping.domain.ShipmentType;
import com.bookworm.bookstore.shipping.domain.ShippingZone;
import com.bookworm.bookstore.shipping.repository.ShipmentRepository;
import com.bookworm.bookstore.support.IntegrationTest;
import com.bookworm.bookstore.support.MutableClock;
import com.bookworm.bookstore.support.SeedData;
import com.bookworm.bookstore.user.domain.User;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static com.bookworm.bookstore.support.AuthSupport.asAdmin;
import static com.bookworm.bookstore.support.AuthSupport.asCustomer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** IT-SHP-01 (FR-70..72). Test clock: Mon 2026-12-07 10:00 IST. */
@IntegrationTest
@Transactional
class ShippingControllerTest {

    @Autowired MockMvc mockMvc;
    @Autowired EntityManager em;
    @Autowired PolicyProvider policyProvider;
    @Autowired ShipmentRepository shipmentRepository;
    @Autowired ApplicationEventPublisher publisher;
    @Autowired MutableClock clock;

    Wp7Fixtures fixtures;
    Book joy;
    Book focus;
    Book vanishingHouse;

    @BeforeEach
    void setUp() {
        fixtures = new Wp7Fixtures(em, policyProvider);
        joy = fixtures.book(SeedData.JOY_OF_MINIMALISM_SLUG);
        focus = fixtures.book(SeedData.ART_OF_FOCUS_SLUG);
        vanishingHouse = fixtures.book(SeedData.VANISHING_HOUSE_SLUG);
    }

    @AfterEach
    void resetClock() {
        clock.reset();
    }

    private ResultActions quote(String body) throws Exception {
        return mockMvc.perform(post("/api/v1/shipping/quote").contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private static String items(String pincode, Book... books) {
        StringBuilder sb = new StringBuilder("{\"pincode\":\"" + pincode + "\",\"items\":[");
        for (int i = 0; i < books.length; i++) {
            sb.append(i == 0 ? "" : ",").append("{\"bookId\":").append(books[i].getId()).append(",\"quantity\":1}");
        }
        return sb.append("]}").toString();
    }

    // ------------------------------------------------------------------ quote / estimate

    @Test
    void localQuoteForSmallOrder() throws Exception {
        quote(items("560034", joy))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pincode").value("560034"))
                .andExpect(jsonPath("$.zone").value("LOCAL"))
                .andExpect(jsonPath("$.subtotal").value(149.00))
                .andExpect(jsonPath("$.deliveryCharge").value(30.00))
                .andExpect(jsonPath("$.freeDeliveryThreshold").value(499.00))
                .andExpect(jsonPath("$.freeDeliveryApplied").value(false))
                .andExpect(jsonPath("$.estimatedDeliveryDate").value("2026-12-09"))
                .andExpect(jsonPath("$.estimatedDays").value(2))
                .andExpect(jsonPath("$.carrier").value("BookWorm Express"));
    }

    @Test
    void nationalQuote() throws Exception {
        quote(items("400001", joy))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.zone").value("NATIONAL"))
                .andExpect(jsonPath("$.deliveryCharge").value(80.00))
                .andExpect(jsonPath("$.estimatedDeliveryDate").value("2026-12-11"));
    }

    @Test
    void freeDeliveryAtThreshold() throws Exception {
        quote(items("400001", joy, focus))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.zone").value("NATIONAL"))
                .andExpect(jsonPath("$.subtotal").value(548.00))
                .andExpect(jsonPath("$.deliveryCharge").value(0.00))
                .andExpect(jsonPath("$.freeDeliveryApplied").value(true));
    }

    @Test
    void ebookOnlyIsDigital() throws Exception {
        quote(items("400001", vanishingHouse))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.zone").value("DIGITAL"))
                .andExpect(jsonPath("$.deliveryCharge").value(0.00))
                .andExpect(jsonPath("$.estimatedDeliveryDate").value("2026-12-07"))
                .andExpect(jsonPath("$.estimatedDays").value(0))
                .andExpect(jsonPath("$.carrier").value("DIGITAL"));
    }

    @Test
    void etaOnSundayShiftsToMonday() throws Exception {
        clock.advance(Duration.ofDays(2)); // Wed 2026-12-09: + 2 days + 2 (NATIONAL) = Sun 12-13
        quote(items("400001", joy))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estimatedDeliveryDate").value("2026-12-14"))
                .andExpect(jsonPath("$.estimatedDays").value(5));
    }

    @Test
    void estimateForOneBook() throws Exception {
        mockMvc.perform(get("/api/v1/shipping/estimate").param("bookId", joy.getId().toString())
                        .param("pincode", "560034"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.zone").value("LOCAL"))
                .andExpect(jsonPath("$.deliveryCharge").value(30.00))
                .andExpect(jsonPath("$.estimatedDeliveryDate").value("2026-12-09"));
    }

    @Test
    void estimateValidationAndVisibility() throws Exception {
        mockMvc.perform(get("/api/v1/shipping/estimate").param("bookId", joy.getId().toString())
                        .param("pincode", "012345"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        mockMvc.perform(get("/api/v1/shipping/estimate").param("bookId", "999999").param("pincode", "560034"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        Book membersOnly = fixtures.book(SeedData.ART_OF_FOCUS_COLLECTORS_SLUG);
        quote(items("560034", membersOnly)).andExpect(status().isNotFound());
        mockMvc.perform(post("/api/v1/shipping/quote").with(asCustomer(1L))
                        .contentType(MediaType.APPLICATION_JSON).content(items("560034", membersOnly)))
                .andExpect(status().isOk());
    }

    @Test
    void quoteValidation() throws Exception {
        quote("{\"pincode\":\"560034\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value("items"));
        quote("{\"pincode\":\"56003\",\"items\":[{\"bookId\":" + joy.getId() + ",\"quantity\":1}]}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("pincode"));
        quote("{\"pincode\":\"560034\",\"items\":[{\"bookId\":" + joy.getId() + ",\"quantity\":11}]}")
                .andExpect(status().isBadRequest());
    }

    @Test
    void quoteForAuthenticatedCart() throws Exception {
        User user = fixtures.newUser();
        mockMvc.perform(post("/api/v1/shipping/quote").with(asCustomer(user.getId()))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"pincode\":\"560034\"}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("CART_EMPTY"));
        fixtures.cart(user, joy, 2);
        mockMvc.perform(post("/api/v1/shipping/quote").with(asCustomer(user.getId()))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"pincode\":\"400001\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subtotal").value(298.00))
                .andExpect(jsonPath("$.zone").value("NATIONAL"))
                .andExpect(jsonPath("$.deliveryCharge").value(80.00));
    }

    // ------------------------------------------------------------------ shipments (listener + endpoints)

    private void changed(Order order, OrderStatus from, OrderStatus to) {
        fixtures.setStatus(order, to);
        publisher.publishEvent(new OrderStatusChangedEvent(order.getId(), order.getUser().getId(), from, to,
                clock.instant()));
    }

    @Test
    void shipmentFollowsOrderLifecycleIncludingReturn() throws Exception {
        User user = fixtures.newUser();
        Order order = fixtures.order(user, joy, "179.45", "560034", ShippingZone.LOCAL, LocalDate.of(2026, 12, 9));

        changed(order, OrderStatus.PENDING_PAYMENT, OrderStatus.CONFIRMED);
        publisher.publishEvent(new OrderStatusChangedEvent(order.getId(), user.getId(),
                OrderStatus.PENDING_PAYMENT, OrderStatus.CONFIRMED, clock.instant())); // duplicate → no 2nd shipment
        List<Shipment> shipments = shipmentRepository.findByOrderIdOrderByCreatedAtAscIdAsc(order.getId());
        assertThat(shipments).hasSize(1);
        Shipment forward = shipments.get(0);
        assertThat(forward.getType()).isEqualTo(ShipmentType.FORWARD);
        assertThat(forward.getStatus()).isEqualTo(ShipmentStatus.CREATED);
        assertThat(forward.getTrackingNumber()).matches("BWTRK\\d{10}");

        mockMvc.perform(get("/api/v1/orders/{id}/shipments", order.getId()).with(asCustomer(user.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].orderId").value(order.getId()))
                .andExpect(jsonPath("$[0].orderNumber").value(order.getOrderNumber()))
                .andExpect(jsonPath("$[0].type").value("FORWARD"))
                .andExpect(jsonPath("$[0].status").value("CREATED"))
                .andExpect(jsonPath("$[0].carrier").value("BookWorm Express"))
                .andExpect(jsonPath("$[0].zone").value("LOCAL"))
                .andExpect(jsonPath("$[0].shippingCharge").value(30.45))
                .andExpect(jsonPath("$[0].destinationPincode").value("560034"))
                .andExpect(jsonPath("$[0].estimatedDeliveryDate").value("2026-12-09"))
                .andExpect(jsonPath("$[0].shippedAt").doesNotExist());

        clock.advance(Duration.ofHours(5));
        changed(order, OrderStatus.CONFIRMED, OrderStatus.SHIPPED);
        assertThat(forward.getStatus()).isEqualTo(ShipmentStatus.IN_TRANSIT);
        assertThat(forward.getShippedAt()).isEqualTo(Instant.parse("2026-12-07T09:30:00Z"));

        clock.advance(Duration.ofDays(1));
        changed(order, OrderStatus.SHIPPED, OrderStatus.DELIVERED);
        assertThat(forward.getStatus()).isEqualTo(ShipmentStatus.DELIVERED);
        assertThat(forward.getDeliveredAt()).isEqualTo(Instant.parse("2026-12-08T09:30:00Z"));

        changed(order, OrderStatus.DELIVERED, OrderStatus.RETURN_REQUESTED);
        Shipment ret = shipmentRepository.findFirstByOrderIdAndType(order.getId(), ShipmentType.RETURN).orElseThrow();
        assertThat(ret.getStatus()).isEqualTo(ShipmentStatus.CREATED);
        assertThat(ret.getShippingCharge()).isEqualByComparingTo("0.00");
        assertThat(ret.getEstimatedDeliveryDate()).isEqualTo(LocalDate.of(2026, 12, 11)); // Tue + 3
        assertThat(ret.getCarrier()).isEqualTo("BookWorm Express");

        changed(order, OrderStatus.RETURN_REQUESTED, OrderStatus.RETURNED);
        assertThat(ret.getStatus()).isEqualTo(ShipmentStatus.DELIVERED);
        assertThat(forward.getStatus()).isEqualTo(ShipmentStatus.DELIVERED);

        mockMvc.perform(get("/api/v1/orders/{id}/shipments", order.getId()).with(asCustomer(user.getId())))
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].type").value("FORWARD"))
                .andExpect(jsonPath("$[1].type").value("RETURN"))
                .andExpect(jsonPath("$[1].status").value("DELIVERED"));
    }

    @Test
    void returnPickupOnSundayShiftsToMonday() {
        clock.advance(Duration.ofDays(3)); // Thu 12-10 + 3 = Sun 12-13 → Mon 12-14
        User user = fixtures.newUser();
        Order order = fixtures.order(user, joy, "179.45");
        changed(order, OrderStatus.DELIVERED, OrderStatus.RETURN_REQUESTED);
        Shipment ret = shipmentRepository.findFirstByOrderIdAndType(order.getId(), ShipmentType.RETURN).orElseThrow();
        assertThat(ret.getEstimatedDeliveryDate()).isEqualTo(LocalDate.of(2026, 12, 14));
    }

    @Test
    void cancellationCancelsForwardShipment() {
        User user = fixtures.newUser();
        Order order = fixtures.order(user, vanishingHouse, "103.95", "400001", ShippingZone.DIGITAL,
                LocalDate.of(2026, 12, 7));
        changed(order, OrderStatus.PENDING_PAYMENT, OrderStatus.CONFIRMED);
        Shipment forward = shipmentRepository.findFirstByOrderIdAndType(order.getId(), ShipmentType.FORWARD)
                .orElseThrow();
        assertThat(forward.getCarrier()).isEqualTo("DIGITAL");
        assertThat(forward.getZone()).isEqualTo(ShippingZone.DIGITAL);
        changed(order, OrderStatus.CONFIRMED, OrderStatus.CANCELLED);
        assertThat(forward.getStatus()).isEqualTo(ShipmentStatus.CANCELLED);
        assertThat(forward.getCancelledAt()).isEqualTo(clock.instant());
    }

    @Test
    void cancellingUnpaidOrderCreatesNoShipment() {
        User user = fixtures.newUser();
        Order order = fixtures.order(user, joy, "179.45");
        changed(order, OrderStatus.PENDING_PAYMENT, OrderStatus.CANCELLED);
        assertThat(shipmentRepository.findByOrderIdOrderByCreatedAtAscIdAsc(order.getId())).isEmpty();
    }

    @Test
    void shipmentAccessIsOwnerOrAdminOnly() throws Exception {
        User owner = fixtures.newUser();
        User other = fixtures.newUser();
        Order order = fixtures.order(owner, joy, "179.45");
        changed(order, OrderStatus.PENDING_PAYMENT, OrderStatus.CONFIRMED);
        String tracking = shipmentRepository.findFirstByOrderIdAndType(order.getId(), ShipmentType.FORWARD)
                .orElseThrow().getTrackingNumber();

        mockMvc.perform(get("/api/v1/orders/{id}/shipments", order.getId()).with(asCustomer(other.getId())))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        mockMvc.perform(get("/api/v1/orders/{id}/shipments", order.getId()).with(asAdmin(other.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));
        mockMvc.perform(get("/api/v1/shipments/track/{t}", tracking).with(asCustomer(owner.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trackingNumber").value(tracking))
                .andExpect(jsonPath("$.status").value("CREATED"));
        mockMvc.perform(get("/api/v1/shipments/track/{t}", tracking).with(asCustomer(other.getId())))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/shipments/track/{t}", tracking).with(asAdmin(other.getId())))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/shipments/track/{t}", "BWTRK9999999999").with(asCustomer(owner.getId())))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/shipments/track/{t}", tracking))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void seededReaderShipmentIsTrackable() throws Exception {
        Long readerId = ((Number) em.createQuery("select u.id from User u where u.email = :e")
                .setParameter("e", SeedData.READER_EMAIL).getSingleResult()).longValue();
        mockMvc.perform(get("/api/v1/shipments/track/{t}", SeedData.READER_TRACKING_NUMBER)
                        .with(asCustomer(readerId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderNumber").value(SeedData.READER_ORDER_NUMBER))
                .andExpect(jsonPath("$.status").value("DELIVERED"));
    }
}
