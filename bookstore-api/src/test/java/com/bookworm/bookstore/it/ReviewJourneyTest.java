package com.bookworm.bookstore.it;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** JT-09 reviews: verified-purchase flag and rating maths through the API (FR-25..28). */
@JourneyTest
class ReviewJourneyTest extends JourneySupport {

    @Test
    @DisplayName("JT-09 review before purchase is unverified; after a paid order it is verified; ratings follow")
    void verifiedPurchaseReviews() throws Exception {
        long kitten = bookId("the-lost-kitten");
        Customer c = register();
        Resp before = guestGet("/books/" + kitten).expect(200);
        int count0 = before.integer("$.ratingCount");

        Resp early = post("/books/" + kitten + "/reviews", "{\"rating\":1,\"comment\":\"Not bought yet\"}", c.token())
                .expect(201);
        assertThat(early.bool("$.verifiedPurchase")).isFalse();
        assertThat(early.bool("$.mine")).isTrue();
        assertThat(early.str("$.reviewerName")).isEqualTo("Journey T.");
        assertThat(guestGet("/books/" + kitten).expect(200).integer("$.ratingCount")).isEqualTo(count0 + 1);
        post("/books/" + kitten + "/reviews", "{\"rating\":2}", c.token()).expectProblem(409, "DUPLICATE_REVIEW");
        delete("/reviews/" + early.id("$.id"), c.token()).expect(204);
        Resp restored = guestGet("/books/" + kitten).expect(200);
        assertThat(restored.integer("$.ratingCount")).isEqualTo(count0);
        assertThat(restored.money("$.ratingAverage")).isEqualByComparingTo(before.money("$.ratingAverage"));

        // buy it
        long addressId = address(c, "560034", "Bengaluru");
        addToCart(c, kitten, 1);
        long orderId = placeOrder(c, addressId, null, 0).id("$.id");
        // an unpaid order is not a purchase yet
        Resp unpaid = post("/books/" + kitten + "/reviews", "{\"rating\":4}", c.token()).expect(201);
        assertThat(unpaid.bool("$.verifiedPurchase")).isFalse();
        delete("/reviews/" + unpaid.id("$.id"), c.token()).expect(204);
        payByCard(c, orderId);

        Resp verified = post("/books/" + kitten + "/reviews", "{\"rating\":5,\"comment\":\"Lovely story\"}",
                c.token()).expect(201);
        assertThat(verified.bool("$.verifiedPurchase")).isTrue();
        long reviewId = verified.id("$.id");
        Resp after = guestGet("/books/" + kitten).expect(200);
        assertThat(after.integer("$.ratingCount")).isEqualTo(count0 + 1);
        assertThat(after.money("$.ratingAverage")).isGreaterThanOrEqualTo(before.money("$.ratingAverage"));

        Resp list = get("/books/" + kitten + "/reviews", c.token()).expect(200);
        assertThat(list.<List<Integer>>read("$.content[?(@.mine == true)].id")).containsExactly((int) reviewId);

        // edit own; someone else cannot
        assertThat(put("/reviews/" + reviewId, "{\"rating\":4,\"comment\":\"Lovely story, edited\"}", c.token())
                .expect(200).integer("$.rating")).isEqualTo(4);
        Customer other = register();
        put("/reviews/" + reviewId, "{\"rating\":1}", other.token()).expectProblem(404, "NOT_FOUND");
        delete("/reviews/" + reviewId, other.token()).expectProblem(404, "NOT_FOUND");

        // clean up the shared rating
        delete("/reviews/" + reviewId, c.token()).expect(204);
        assertThat(guestGet("/books/" + kitten).expect(200).integer("$.ratingCount")).isEqualTo(count0);
    }
}
