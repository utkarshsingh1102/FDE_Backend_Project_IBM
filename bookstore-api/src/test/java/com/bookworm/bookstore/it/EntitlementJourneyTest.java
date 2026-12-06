package com.bookworm.bookstore.it;

import com.bookworm.bookstore.support.SeedData;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** JT-07 guest browsing vs members-only entitlement (FR-05, FR-21). */
@JourneyTest
class EntitlementJourneyTest extends JourneySupport {

    @Test
    @DisplayName("JT-07 guests browse the public catalogue only; members can view, cart and buy members-only books")
    void membersOnlyBooks() throws Exception {
        long collectors = bookId(SeedData.ART_OF_FOCUS_COLLECTORS_SLUG);

        // guest: public browse works without a token …
        assertThat(guestGet("/categories").expect(200).<List<?>>read("$")).hasSize(SeedData.CATEGORY_COUNT);
        guestGet("/store/policy").expect(200);
        guestGet("/sections/bestsellers").expect(200);
        Resp guestSelfHelp = guestGet("/books?category=self-help&size=100").expect(200);
        assertThat(guestSelfHelp.<List<String>>read("$.content[*].slug"))
                .contains(SeedData.JOY_OF_MINIMALISM_SLUG)
                .doesNotContain(SeedData.ART_OF_FOCUS_COLLECTORS_SLUG);
        Resp guestAll = guestGet("/books?size=100").expect(200);
        assertThat(guestAll.<List<String>>read("$.content[*].slug"))
                .doesNotContain(SeedData.ART_OF_FOCUS_COLLECTORS_SLUG, SeedData.BENEATH_THE_STARS_SIGNED_SLUG);
        int guestTotal = guestAll.integer("$.totalElements");
        // … but members-only books do not exist for guests
        guestGet("/books/" + collectors).expectProblem(404, "NOT_FOUND");
        guestGet("/books/" + collectors + "/related").expectProblem(404, "NOT_FOUND");
        // and anything personal needs a token
        post("/cart/items", "{\"bookId\":%d,\"quantity\":1}".formatted(collectors), null)
                .expectProblem(401, "UNAUTHORIZED");
        guestGet("/cart").expectProblem(401, "UNAUTHORIZED");
        guestGet("/wallet").expectProblem(401, "UNAUTHORIZED");

        // member
        Customer c = register();
        Resp all = get("/books?size=100", c.token()).expect(200);
        assertThat(all.integer("$.totalElements")).isEqualTo(guestTotal + 2);
        assertThat(all.<List<String>>read("$.content[*].slug")).contains(SeedData.ART_OF_FOCUS_COLLECTORS_SLUG);
        Resp detail = get("/books/" + collectors, c.token()).expect(200);
        assertThat(detail.money("$.price")).isEqualByComparingTo("899.00");

        int stockBefore = stock(collectors);
        addToCart(c, collectors, 1);
        long addressId = address(c, "560001", "Bengaluru");
        Resp placed = placeOrder(c, addressId, null, 0);
        long orderId = placed.id("$.id");
        // 899 ≥ 499 → free delivery; tax 44.95
        assertThat(placed.money("$.priceSummary.totalAmount")).isEqualByComparingTo("943.95");
        payByCard(c, orderId);
        assertThat(stock(collectors)).isEqualTo(stockBefore - 1);

        // leave the shared stock as it was
        post("/orders/" + orderId + "/cancel", "{\"reason\":\"entitlement journey cleanup\"}", c.token()).expect(200);
        assertThat(stock(collectors)).isEqualTo(stockBefore);
    }
}
