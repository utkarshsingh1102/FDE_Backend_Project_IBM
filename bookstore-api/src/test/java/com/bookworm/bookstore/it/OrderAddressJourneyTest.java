package com.bookworm.bookstore.it;

import com.bookworm.bookstore.support.SeedData;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** JT-10 modifying the delivery address of an order (FR-54), including the shipment follow-up. */
@JourneyTest
class OrderAddressJourneyTest extends JourneySupport {

    @Test
    @DisplayName("JT-10 re-price while unpaid; after payment only same-charge changes, and the shipment follows")
    void modifyOrderAddress() throws Exception {
        Customer c = register();
        long joy = bookId(SeedData.JOY_OF_MINIMALISM_SLUG);
        long local = address(c, "560034", "Bengaluru");
        long mumbai = address(c, "400001", "Mumbai");
        long kolkata = address(c, "700001", "Kolkata");
        addToCart(c, joy, 1);

        Resp placed = placeOrder(c, local, null, 0);
        long orderId = placed.id("$.id");
        assertThat(placed.str("$.shippingZone")).isEqualTo("LOCAL");
        assertThat(placed.money("$.priceSummary.deliveryCharge")).isEqualByComparingTo("30.00");
        assertThat(placed.money("$.priceSummary.totalAmount")).isEqualByComparingTo("186.45");

        Resp moved = patch("/orders/" + orderId + "/address", "{\"addressId\":%d}".formatted(mumbai), c.token())
                .expect(200);
        assertThat(moved.str("$.shippingZone")).isEqualTo("NATIONAL");
        assertThat(moved.str("$.shippingAddress.pincode")).isEqualTo("400001");
        assertThat(moved.money("$.priceSummary.deliveryCharge")).isEqualByComparingTo("80.00");
        assertThat(moved.money("$.priceSummary.taxAmount")).isEqualByComparingTo("7.45");
        assertThat(moved.money("$.priceSummary.totalAmount")).isEqualByComparingTo("236.45");

        long paymentId = initiatePayment(c, orderId, "CREDIT_CARD");
        assertThat(get("/payments/" + paymentId, c.token()).expect(200).money("$.amount"))
                .isEqualByComparingTo("236.45");
        completePayment(c, paymentId, GOOD_CARD);
        assertThat(order(c, orderId).str("$.status")).isEqualTo("CONFIRMED");
        assertThat(shipments(c, orderId).str("$[0].destinationPincode")).isEqualTo("400001");

        // another NATIONAL address keeps the charge → allowed; the shipment follows
        Resp kol = patch("/orders/" + orderId + "/address", "{\"addressId\":%d}".formatted(kolkata), c.token())
                .expect(200);
        assertThat(kol.str("$.shippingAddress.city")).isEqualTo("Kolkata");
        assertThat(kol.money("$.priceSummary.totalAmount")).isEqualByComparingTo("236.45");
        Resp shipment = shipments(c, orderId);
        assertThat(shipment.str("$[0].destinationPincode")).isEqualTo("700001");
        assertThat(shipment.str("$[0].estimatedDeliveryDate")).isEqualTo(kol.str("$.estimatedDeliveryDate"));

        // LOCAL would change the charge (80 → 30) → rejected, nothing changes
        patch("/orders/" + orderId + "/address", "{\"addressId\":%d}".formatted(local), c.token())
                .expectProblem(422, "ADDRESS_CHANGE_REPRICES_ORDER");
        assertThat(order(c, orderId).str("$.shippingAddress.pincode")).isEqualTo("700001");
        assertThat(shipments(c, orderId).str("$[0].destinationPincode")).isEqualTo("700001");

        // someone else's address / order
        Customer other = register();
        long othersAddress = address(other, "560001", "Bengaluru");
        patch("/orders/" + orderId + "/address", "{\"addressId\":%d}".formatted(othersAddress), c.token())
                .expectProblem(404, "NOT_FOUND");
        patch("/orders/" + orderId + "/address", "{\"addressId\":%d}".formatted(othersAddress), other.token())
                .expectProblem(404, "NOT_FOUND");
        patch("/orders/" + orderId + "/address", "{}", c.token()).expectProblem(400, "VALIDATION_FAILED");
    }

    @Test
    @DisplayName("JT-10c re-priced after a payment was initiated: completing it charges the new total (no underpayment)")
    void addressChangeBetweenInitiateAndComplete() throws Exception {
        Customer c = register();
        long local = address(c, "560034", "Bengaluru");
        long mumbai = address(c, "400001", "Mumbai");
        addToCart(c, bookId(SeedData.JOY_OF_MINIMALISM_SLUG), 1);
        long orderId = placeOrder(c, local, null, 0).id("$.id");

        long paymentId = initiatePayment(c, orderId, "UPI");
        assertThat(get("/payments/" + paymentId, c.token()).expect(200).money("$.amount"))
                .isEqualByComparingTo("186.45");
        patch("/orders/" + orderId + "/address", "{\"addressId\":%d}".formatted(mumbai), c.token()).expect(200);

        Resp paid = completePayment(c, paymentId, "{\"upiId\":\"riya@okaxis\"}");
        assertThat(paid.str("$.status")).isEqualTo("SUCCESS");
        assertThat(paid.money("$.amount")).isEqualByComparingTo("236.45");
        Resp confirmed = order(c, orderId);
        assertThat(confirmed.str("$.status")).isEqualTo("CONFIRMED");
        assertThat(confirmed.money("$.priceSummary.totalAmount")).isEqualByComparingTo("236.45");

        // and the refund on cancellation is the amount actually charged
        post("/orders/" + orderId + "/cancel", null, c.token()).expect(200);
        assertThat(get("/orders/" + orderId + "/payments", c.token()).expect(200).money("$[0].refunds[0].amount"))
                .isEqualByComparingTo("236.45");
    }

    @Test
    @DisplayName("JT-10b free-delivery order moved LOCAL → NATIONAL after payment: shipment zone, pincode and ETA follow")
    void addressChangeAfterConfirmationReroutesShipment() throws Exception {
        Customer c = register();
        HappyOrder o = placeHappyOrder(c);                 // 548 ≥ 499 → free delivery in every zone
        payByCard(c, o.orderId());
        Resp before = shipments(c, o.orderId());
        assertThat(before.str("$[0].zone")).isEqualTo("LOCAL");
        assertThat(before.str("$[0].estimatedDeliveryDate")).isEqualTo("2026-12-10");
        String tracking = before.str("$[0].trackingNumber");

        long mumbai = address(c, "400001", "Mumbai");
        Resp moved = patch("/orders/" + o.orderId() + "/address", "{\"addressId\":%d}".formatted(mumbai), c.token())
                .expect(200);
        assertThat(moved.str("$.shippingZone")).isEqualTo("NATIONAL");
        assertThat(moved.money("$.priceSummary.deliveryCharge")).isEqualByComparingTo("0.00");
        String newEta = moved.str("$.estimatedDeliveryDate");
        assertThat(newEta).isGreaterThan("2026-12-10");

        Resp after = shipments(c, o.orderId());
        assertThat(after.str("$[0].trackingNumber")).isEqualTo(tracking);
        assertThat(after.str("$[0].status")).isEqualTo("CREATED");
        assertThat(after.str("$[0].zone")).isEqualTo("NATIONAL");
        assertThat(after.str("$[0].destinationPincode")).isEqualTo("400001");
        assertThat(after.str("$[0].estimatedDeliveryDate")).isEqualTo(newEta);
        assertThat(rows("select destination_pincode, zone from shipments where tracking_number = ?", tracking))
                .singleElement()
                .satisfies(r -> {
                    assertThat(r.get("destination_pincode")).isEqualTo("400001");
                    assertThat(r.get("zone")).isEqualTo("NATIONAL");
                });

        // the return pickup is created from the current address
        String admin = adminToken();
        adminStatus(admin, o.orderId(), "SHIPPED").expect(200);
        adminStatus(admin, o.orderId(), "DELIVERED").expect(200);
        post("/orders/" + o.orderId() + "/return", "{\"reason\":\"Wrong city\"}", c.token()).expect(200);
        assertThat(shipments(c, o.orderId()).str("$[1].destinationPincode")).isEqualTo("400001");
    }
}
