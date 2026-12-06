package com.bookworm.bookstore.it;

import com.bookworm.bookstore.support.SeedData;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** JT-05 fulfilment and return; JT-08 buy it again and recommendations after a delivered order. */
@JourneyTest
class FulfilmentJourneyTest extends JourneySupport {

    @Test
    @DisplayName("JT-05 paid → SHIPPED → DELIVERED → return requested → RETURNED: refund, stock, points; coupon stays used")
    void fulfilmentAndReturn() throws Exception {
        Customer c = register();
        String admin = adminToken();
        int joyStock = stock(bookId(SeedData.JOY_OF_MINIMALISM_SLUG));
        int focusStock = stock(bookId(SeedData.ART_OF_FOCUS_SLUG));
        int joySold = copiesSold(bookId(SeedData.JOY_OF_MINIMALISM_SLUG));
        int couponUsed = couponUsedCount("WELCOME100");
        HappyOrder o = placeHappyOrder(c);
        payByCard(c, o.orderId());
        assertThat(copiesSold(o.joyId())).isEqualTo(joySold + 1);

        // customers cannot drive the lifecycle
        adminStatus(c.token(), o.orderId(), "SHIPPED").expectProblem(403, "FORBIDDEN");
        // return before delivery is a state error
        post("/orders/" + o.orderId() + "/return", "{\"reason\":\"Not needed\"}", c.token())
                .expectProblem(422, "INVALID_ORDER_STATE");

        clock.advance(Duration.ofHours(20));
        c = relogin(c);
        admin = adminToken();
        assertThat(adminStatus(admin, o.orderId(), "SHIPPED").expect(200).str("$.status")).isEqualTo("SHIPPED");
        assertThat(shipments(c, o.orderId()).str("$[0].status")).isEqualTo("IN_TRANSIT");
        // shipped orders can neither be cancelled by the customer nor re-addressed
        post("/orders/" + o.orderId() + "/cancel", "{}", c.token()).expectProblem(422, "INVALID_ORDER_STATE");
        patch("/orders/" + o.orderId() + "/address", "{\"addressId\":%d}".formatted(o.addressId()), c.token())
                .expectProblem(422, "INVALID_ORDER_STATE");

        clock.advance(Duration.ofDays(2));
        c = relogin(c);
        admin = adminToken();
        Resp delivered = adminStatus(admin, o.orderId(), "DELIVERED").expect(200);
        assertThat(delivered.str("$.status")).isEqualTo("DELIVERED");
        assertThat(order(c, o.orderId()).bool("$.canReturn")).isTrue();
        Resp forward = shipments(c, o.orderId());
        assertThat(forward.str("$[0].status")).isEqualTo("DELIVERED");
        assertThat(forward.str("$[0].deliveredAt")).isNotNull();

        clock.advance(Duration.ofDays(3));
        c = relogin(c);
        admin = adminToken();
        Resp requested = post("/orders/" + o.orderId() + "/return", "{\"reason\":\"Pages were damaged\"}", c.token())
                .expect(200);
        assertThat(requested.str("$.status")).isEqualTo("RETURN_REQUESTED");
        assertThat(requested.str("$.returnReason")).isEqualTo("Pages were damaged");
        Resp withReturn = shipments(c, o.orderId());
        assertThat(withReturn.<List<String>>read("$[*].type")).containsExactly("FORWARD", "RETURN");
        assertThat(withReturn.str("$[1].status")).isEqualTo("CREATED");
        // stock is restored only when the store receives the books
        assertThat(stock(o.joyId())).isEqualTo(joyStock - 1);

        Resp returned = adminStatus(admin, o.orderId(), "RETURNED").expect(200);
        assertThat(returned.str("$.status")).isEqualTo("RETURNED");
        // newest first
        assertThat(returned.<List<String>>read("$.statusHistory[*].toStatus")).containsExactly("RETURNED",
                "RETURN_REQUESTED", "DELIVERED", "SHIPPED", "CONFIRMED", "PENDING_PAYMENT");
        assertThat(shipments(c, o.orderId()).str("$[1].status")).isEqualTo("DELIVERED");

        Resp payments = get("/orders/" + o.orderId() + "/payments", c.token()).expect(200);
        assertThat(payments.str("$[0].status")).isEqualTo("REFUNDED");
        assertThat(payments.str("$[0].refunds[0].destination")).isEqualTo("ORIGINAL_METHOD");
        assertThat(payments.money("$[0].refunds[0].amount")).isEqualByComparingTo("417.90");
        assertThat(stock(o.joyId())).isEqualTo(joyStock);
        assertThat(stock(o.focusId())).isEqualTo(focusStock);
        assertThat(copiesSold(o.joyId())).isEqualTo(joySold);
        assertThat(wallet(c).integer("$.giftPoints")).isEqualTo(50);
        assertThat(pointLedger(c.id()))
                .containsExactly("WELCOME_BONUS:50", "REDEEM:-50", "EARN:4", "RESTORE:50", "REVERSAL:-4");

        // BR-ORD-5: the coupon is not released on return
        assertThat(redemptions(o.orderId())).isEqualTo(1);
        assertThat(couponUsedCount("WELCOME100")).isEqualTo(couponUsed + 1);
        addToCart(c, o.joyId(), 1);
        addToCart(c, o.focusId(), 1);
        Resp coupon = post("/coupons/validate", "{\"code\":\"WELCOME100\"}", c.token()).expect(200);
        assertThat(coupon.bool("$.valid")).isFalse();
        assertThat(coupon.str("$.reasonCode")).isEqualTo("COUPON_USAGE_EXCEEDED");

        post("/orders/" + o.orderId() + "/return", "{\"reason\":\"again please\"}", c.token())
                .expectProblem(422, "INVALID_ORDER_STATE");
        adminStatus(admin, o.orderId(), "SHIPPED").expectProblem(422, "INVALID_STATUS_TRANSITION");
    }

    @Test
    @DisplayName("JT-05b return after the 7-day window is rejected")
    void returnAfterWindowRejected() throws Exception {
        Customer c = register();
        String admin = adminToken();
        HappyOrder o = placeHappyOrder(c);
        payByCard(c, o.orderId());
        adminStatus(admin, o.orderId(), "SHIPPED").expect(200);
        adminStatus(admin, o.orderId(), "DELIVERED").expect(200);

        clock.advance(Duration.ofDays(7).plusSeconds(1));
        c = relogin(c);
        assertThat(order(c, o.orderId()).bool("$.canReturn")).isFalse();
        post("/orders/" + o.orderId() + "/return", "{\"reason\":\"Too late\"}", c.token())
                .expectProblem(422, "RETURN_WINDOW_EXPIRED");
        assertThat(order(c, o.orderId()).str("$.status")).isEqualTo("DELIVERED");
    }

    @Test
    @DisplayName("JT-08 buy it again refills the cart; recommendations exclude purchased books")
    void buyAgainAndRecommendations() throws Exception {
        Customer c = register();
        String admin = adminToken();
        HappyOrder o = placeHappyOrder(c);
        payByCard(c, o.orderId());
        adminStatus(admin, o.orderId(), "SHIPPED").expect(200);
        adminStatus(admin, o.orderId(), "DELIVERED").expect(200);

        assertThat(get("/cart/count", c.token()).expect(200).integer("$.totalQuantity")).isZero();
        Resp again = post("/orders/" + o.orderId() + "/buy-again", null, c.token()).expect(200);
        assertThat(again.<List<Integer>>read("$.addedBookIds"))
                .containsExactlyInAnyOrder((int) o.joyId(), (int) o.focusId());
        assertThat(again.<List<?>>read("$.skipped")).isEmpty();
        Resp cart = get("/cart", c.token()).expect(200);
        assertThat(cart.<List<Integer>>read("$.items[*].bookId"))
                .containsExactlyInAnyOrder((int) o.joyId(), (int) o.focusId());
        assertThat(cart.money("$.summary.subtotal")).isEqualByComparingTo("548.00");

        Resp recommended = get("/sections/recommended", c.token()).expect(200);
        List<Integer> ids = recommended.read("$[*].id");
        assertThat(ids).isNotEmpty().doesNotContain((int) o.joyId(), (int) o.focusId());

        // somebody else's order is invisible
        Customer other = register();
        post("/orders/" + o.orderId() + "/buy-again", null, other.token()).expectProblem(404, "NOT_FOUND");
    }
}
