package com.bookworm.bookstore.it;

import com.bookworm.bookstore.support.SeedData;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** JT-04 failed payments then a successful retry; JT-06 wallet payment cancelled → refund to the wallet. */
@JourneyTest
class PaymentJourneyTest extends JourneySupport {

    @Test
    @DisplayName("JT-04 declined card, declined UPI, insufficient wallet, top-up, wallet success")
    void failedPaymentsThenRetry() throws Exception {
        Customer c = register();
        long joy = bookId(SeedData.JOY_OF_MINIMALISM_SLUG);
        long addressId = address(c, "560034", "Bengaluru");
        addToCart(c, joy, 1);
        Resp placed = placeOrder(c, addressId, null, 0);
        long orderId = placed.id("$.id");
        // 149.00 + 5 % tax 7.45 + LOCAL delivery 30.00 (below the 499 free-delivery threshold)
        assertThat(placed.money("$.priceSummary.deliveryCharge")).isEqualByComparingTo("30.00");
        assertThat(placed.money("$.priceSummary.totalAmount")).isEqualByComparingTo("186.45");

        Resp card = completePayment(c, initiatePayment(c, orderId, "CREDIT_CARD"), DECLINED_CARD);
        assertThat(card.str("$.status")).isEqualTo("FAILED");
        assertThat(card.str("$.failureReason")).isEqualTo("Card declined by issuer");
        Resp afterCard = order(c, orderId);
        assertThat(afterCard.str("$.status")).isEqualTo("PENDING_PAYMENT");
        assertThat(afterCard.integer("$.pointsEarned")).isZero();

        Resp upi = completePayment(c, initiatePayment(c, orderId, "UPI"), "{\"upiId\":\"fail@upi\"}");
        assertThat(upi.str("$.status")).isEqualTo("FAILED");
        assertThat(upi.str("$.upiIdMasked")).doesNotContain("fail@upi");

        Resp walletFail = completePayment(c, initiatePayment(c, orderId, "WALLET"), "{}");
        assertThat(walletFail.str("$.status")).isEqualTo("FAILED");
        assertThat(walletFail.str("$.failureReason")).isEqualTo("Insufficient wallet balance");
        assertThat(wallet(c).money("$.balance")).isEqualByComparingTo("0.00");
        assertThat(order(c, orderId).str("$.status")).isEqualTo("PENDING_PAYMENT");

        post("/wallet/top-up", "{\"amount\":1000}", c.token()).expect(200);
        long walletPayment = initiatePayment(c, orderId, "WALLET");
        assertThat(completePayment(c, walletPayment, "{}").str("$.status")).isEqualTo("SUCCESS");
        Resp confirmed = order(c, orderId);
        assertThat(confirmed.str("$.status")).isEqualTo("CONFIRMED");
        assertThat(confirmed.integer("$.pointsEarned")).isEqualTo(1);
        assertThat(wallet(c).money("$.balance")).isEqualByComparingTo("813.55");

        Resp attempts = get("/orders/" + orderId + "/payments", c.token()).expect(200);
        assertThat(attempts.<List<String>>read("$[*].method")).containsExactly("WALLET", "WALLET", "UPI", "CREDIT_CARD");
        assertThat(attempts.<List<String>>read("$[*].status")).containsExactly("SUCCESS", "FAILED", "FAILED", "FAILED");
        assertThat(attempts.id("$[0].id")).isEqualTo(walletPayment);

        // the order can no longer be paid
        post("/payments", "{\"orderId\":%d,\"method\":\"UPI\"}".formatted(orderId), c.token())
                .expectProblem(422, "INVALID_ORDER_STATE");
        // a completed payment cannot be completed again
        post("/payments/" + walletPayment + "/complete", "{}", c.token())
                .expectProblem(409, "PAYMENT_ALREADY_COMPLETED");

        Resp ledger = get("/wallet/transactions", c.token()).expect(200);
        assertThat(ledger.<List<String>>read("$.content[*].type")).containsExactlyInAnyOrder("TOP_UP", "PAYMENT");
    }

    @Test
    @DisplayName("JT-06 eBook paid from the wallet, cancelled → refund to the wallet, DIGITAL shipment cancelled")
    void walletPaymentCancelledRefundsToWallet() throws Exception {
        Customer c = register();
        post("/wallet/top-up", "{\"amount\":500}", c.token()).expect(200);
        long ebook = bookId(SeedData.VANISHING_HOUSE_SLUG);
        long addressId = address(c, "400001", "Mumbai");
        addToCart(c, ebook, 1);

        Resp preview = post("/checkout/preview", checkout(addressId, null, 0), c.token()).expect(200);
        assertThat(preview.str("$.shippingZone")).isEqualTo("DIGITAL");
        assertThat(preview.money("$.priceSummary.deliveryCharge")).isEqualByComparingTo("0.00");
        assertThat(preview.money("$.priceSummary.taxAmount")).isEqualByComparingTo("4.95");
        assertThat(preview.money("$.priceSummary.totalAmount")).isEqualByComparingTo("103.95");
        assertThat(preview.str("$.estimatedDeliveryDate")).isEqualTo("2026-12-07");

        long orderId = placeOrder(c, addressId, null, 0).id("$.id");
        Resp paid = completePayment(c, initiatePayment(c, orderId, "WALLET"), null);
        assertThat(paid.str("$.status")).isEqualTo("SUCCESS");
        assertThat(wallet(c).money("$.balance")).isEqualByComparingTo("396.05");
        Resp shipment = shipments(c, orderId);
        assertThat(shipment.str("$[0].zone")).isEqualTo("DIGITAL");
        assertThat(shipment.str("$[0].status")).isEqualTo("CREATED");

        Resp cancelled = post("/orders/" + orderId + "/cancel", null, c.token()).expect(200);
        assertThat(cancelled.str("$.status")).isEqualTo("CANCELLED");
        Resp payments = get("/orders/" + orderId + "/payments", c.token()).expect(200);
        assertThat(payments.str("$[0].status")).isEqualTo("REFUNDED");
        assertThat(payments.str("$[0].refunds[0].destination")).isEqualTo("WALLET");
        assertThat(payments.money("$[0].refunds[0].amount")).isEqualByComparingTo("103.95");
        assertThat(wallet(c).money("$.balance")).isEqualByComparingTo("500.00");
        assertThat(shipments(c, orderId).str("$[0].status")).isEqualTo("CANCELLED");
        Resp ledger = get("/wallet/transactions", c.token()).expect(200);
        assertThat(ledger.<List<String>>read("$.content[*].type"))
                .containsExactlyInAnyOrder("TOP_UP", "PAYMENT", "REFUND");
    }
}
