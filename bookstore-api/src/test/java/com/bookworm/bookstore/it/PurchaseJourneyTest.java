package com.bookworm.bookstore.it;

import com.bookworm.bookstore.support.SeedData;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** JT-01 happy purchase, JT-02 cancel within 48 h with refund, JT-03 cancel after the window. */
@JourneyTest
class PurchaseJourneyTest extends JourneySupport {

    @Test
    @DisplayName("JT-01 register → browse → cart → coupon → preview → order → pay → confirmed")
    void happyPurchase() throws Exception {
        Customer c = register();
        assertThat(wallet(c).integer("$.giftPoints")).isEqualTo(50);

        // browse as the customer
        assertThat(get("/categories", c.token()).expect(200).<List<?>>read("$")).hasSize(SeedData.CATEGORY_COUNT);
        Resp selfHelp = get("/books?category=self-help", c.token()).expect(200);
        assertThat(selfHelp.<List<String>>read("$.content[*].slug")).contains(SeedData.JOY_OF_MINIMALISM_SLUG,
                SeedData.ART_OF_FOCUS_SLUG);
        long joy = bookId(SeedData.JOY_OF_MINIMALISM_SLUG);
        long focus = bookId(SeedData.ART_OF_FOCUS_SLUG);
        Resp detail = get("/books/" + joy, c.token()).expect(200);
        assertThat(detail.str("$.title")).isEqualTo("Joy of Minimalism");
        assertThat(detail.str("$.publisher.name")).isEqualTo("ABC Publishers");
        get("/books/" + joy + "/related", c.token()).expect(200);

        // cart, address, coupon, preview
        addToCart(c, joy, 1);
        addToCart(c, focus, 1);
        Resp cart = get("/cart", c.token()).expect(200);
        assertThat(cart.money("$.summary.subtotal")).isEqualByComparingTo("548.00");
        long addressId = address(c, "560034", "Bengaluru");
        Resp coupon = post("/coupons/validate", "{\"code\":\"WELCOME100\"}", c.token()).expect(200);
        assertThat(coupon.bool("$.valid")).isTrue();
        assertThat(coupon.money("$.discountAmount")).isEqualByComparingTo("100.00");
        Resp preview = post("/checkout/preview", checkout(addressId, "WELCOME100", 50), c.token()).expect(200);
        assertThat(preview.money("$.priceSummary.subtotal")).isEqualByComparingTo("548.00");
        assertThat(preview.money("$.priceSummary.taxAmount")).isEqualByComparingTo("19.90");
        assertThat(preview.money("$.priceSummary.deliveryCharge")).isEqualByComparingTo("0.00");
        assertThat(preview.money("$.priceSummary.totalAmount")).isEqualByComparingTo("417.90");
        assertThat(preview.integer("$.priceSummary.pointsToEarn")).isEqualTo(4);
        assertThat(preview.str("$.shippingZone")).isEqualTo("LOCAL");

        int joyStock = stock(joy);
        int focusStock = stock(focus);
        int joySold = copiesSold(joy);
        int focusSold = copiesSold(focus);
        int couponUsed = couponUsedCount("WELCOME100");

        // place the order
        Resp placed = placeOrder(c, addressId, "WELCOME100", 50);
        long orderId = placed.id("$.id");
        assertThat(placed.<List<?>>read("$.items")).hasSize(2);
        assertThat(placed.money("$.priceSummary.totalAmount")).isEqualByComparingTo("417.90");
        assertThat(get("/cart/count", c.token()).expect(200).integer("$.totalQuantity")).isZero();
        assertThat(wallet(c).integer("$.giftPoints")).isZero();
        assertThat(stock(joy)).isEqualTo(joyStock - 1);
        assertThat(stock(focus)).isEqualTo(focusStock - 1);
        assertThat(couponUsedCount("WELCOME100")).isEqualTo(couponUsed + 1);
        assertThat(redemptions(orderId)).isEqualTo(1);
        assertThat(shipments(c, orderId).<List<?>>read("$")).isEmpty();

        // pay
        long paymentId = initiatePayment(c, orderId, "CREDIT_CARD");
        assertThat(get("/payments/" + paymentId, c.token()).expect(200).money("$.amount"))
                .isEqualByComparingTo("417.90");
        Resp paid = completePayment(c, paymentId, GOOD_CARD);
        assertThat(paid.str("$.status")).isEqualTo("SUCCESS");
        assertThat(paid.str("$.maskedCard")).isEqualTo("XXXX-XXXX-XXXX-1111");

        Resp confirmed = order(c, orderId);
        assertThat(confirmed.str("$.status")).isEqualTo("CONFIRMED");
        assertThat(confirmed.integer("$.pointsEarned")).isEqualTo(4);
        assertThat(confirmed.str("$.paymentStatus")).isEqualTo("SUCCESS");
        assertThat(confirmed.bool("$.canCancel")).isTrue();
        assertThat(wallet(c).integer("$.giftPoints")).isEqualTo(4);
        assertThat(pointLedger(c.id())).containsExactly("WELCOME_BONUS:50", "REDEEM:-50", "EARN:4");
        assertThat(copiesSold(joy)).isEqualTo(joySold + 1);
        assertThat(copiesSold(focus)).isEqualTo(focusSold + 1);

        Resp shipment = shipments(c, orderId);
        assertThat(shipment.<List<?>>read("$")).hasSize(1);
        assertThat(shipment.str("$[0].type")).isEqualTo("FORWARD");
        assertThat(shipment.str("$[0].status")).isEqualTo("CREATED");
        assertThat(shipment.str("$[0].zone")).isEqualTo("LOCAL");
        assertThat(shipment.str("$[0].destinationPincode")).isEqualTo("560034");
        assertThat(shipment.str("$[0].estimatedDeliveryDate")).isEqualTo("2026-12-10");
        get("/shipments/track/" + shipment.str("$[0].trackingNumber"), c.token()).expect(200);

        Resp confirmation = get("/orders/" + orderId + "/confirmation", c.token()).expect(200);
        assertThat(confirmation.str("$.message")).isEqualTo("Your purchase of the following reads is successful");
        assertThat(confirmation.<List<?>>read("$.items")).hasSize(2);
        assertThat(confirmation.str("$.paymentMethod")).isEqualTo("CREDIT_CARD");
        assertThat(confirmation.str("$.transactionRef")).isEqualTo(paid.str("$.transactionRef"));
        assertThat(confirmation.money("$.totalAmount")).isEqualByComparingTo("417.90");

        Resp history = get("/orders", c.token()).expect(200);
        assertThat(history.<List<Integer>>read("$.content[*].id")).containsExactly((int) orderId);
    }

    @Test
    @DisplayName("JT-02 cancel a confirmed order within 48 h: refund, points, stock, coupon and shipment roll back")
    void cancelWithinWindowRefundsEverything() throws Exception {
        Customer c = register();
        long joy = bookId(SeedData.JOY_OF_MINIMALISM_SLUG);
        long focus = bookId(SeedData.ART_OF_FOCUS_SLUG);
        int joyStock = stock(joy);
        int focusStock = stock(focus);
        int joySold = copiesSold(joy);
        int focusSold = copiesSold(focus);
        int couponUsed = couponUsedCount("WELCOME100");

        HappyOrder o = placeHappyOrder(c);
        payByCard(c, o.orderId());

        clock.advance(Duration.ofHours(47));
        c = relogin(c);
        Resp cancelled = post("/orders/" + o.orderId() + "/cancel", "{\"reason\":\"Ordered by mistake\"}", c.token())
                .expect(200);
        assertThat(cancelled.str("$.status")).isEqualTo("CANCELLED");
        assertThat(cancelled.str("$.cancellationReason")).isEqualTo("Ordered by mistake");
        assertThat(cancelled.bool("$.canCancel")).isFalse();

        Resp payments = get("/orders/" + o.orderId() + "/payments", c.token()).expect(200);
        assertThat(payments.str("$[0].status")).isEqualTo("REFUNDED");
        assertThat(payments.str("$[0].refunds[0].destination")).isEqualTo("ORIGINAL_METHOD");
        assertThat(payments.money("$[0].refunds[0].amount")).isEqualByComparingTo("417.90");

        assertThat(wallet(c).integer("$.giftPoints")).isEqualTo(50);
        assertThat(pointLedger(c.id()))
                .containsExactly("WELCOME_BONUS:50", "REDEEM:-50", "EARN:4", "RESTORE:50", "REVERSAL:-4");
        assertThat(stock(joy)).isEqualTo(joyStock);
        assertThat(stock(focus)).isEqualTo(focusStock);
        assertThat(copiesSold(joy)).isEqualTo(joySold);
        assertThat(copiesSold(focus)).isEqualTo(focusSold);
        assertThat(couponUsedCount("WELCOME100")).isEqualTo(couponUsed);
        assertThat(redemptions(o.orderId())).isZero();
        assertThat(shipments(c, o.orderId()).str("$[0].status")).isEqualTo("CANCELLED");

        // the once-per-customer coupon is usable again
        addToCart(c, o.joyId(), 1);
        addToCart(c, o.focusId(), 1);
        Resp again = post("/coupons/validate", "{\"code\":\"WELCOME100\"}", c.token()).expect(200);
        assertThat(again.bool("$.valid")).isTrue();

        // a second cancel is a state error
        post("/orders/" + o.orderId() + "/cancel", "{}", c.token()).expectProblem(422, "INVALID_ORDER_STATE");
    }

    @Test
    @DisplayName("JT-03 cancel after 48 h is rejected and nothing changes")
    void cancelAfterWindowRejected() throws Exception {
        Customer c = register();
        HappyOrder o = placeHappyOrder(c);
        payByCard(c, o.orderId());
        int joyStock = stock(o.joyId());
        int joySold = copiesSold(o.joyId());

        clock.advance(Duration.ofHours(49));
        c = relogin(c);
        assertThat(order(c, o.orderId()).bool("$.canCancel")).isFalse();
        post("/orders/" + o.orderId() + "/cancel", "{\"reason\":\"too late\"}", c.token())
                .expectProblem(422, "CANCELLATION_WINDOW_EXPIRED");

        Resp after = order(c, o.orderId());
        assertThat(after.str("$.status")).isEqualTo("CONFIRMED");
        assertThat(after.str("$.paymentStatus")).isEqualTo("SUCCESS");
        assertThat(stock(o.joyId())).isEqualTo(joyStock);
        assertThat(copiesSold(o.joyId())).isEqualTo(joySold);
        assertThat(wallet(c).integer("$.giftPoints")).isEqualTo(4);
        assertThat(shipments(c, o.orderId()).str("$[0].status")).isEqualTo("CREATED");
    }
}
