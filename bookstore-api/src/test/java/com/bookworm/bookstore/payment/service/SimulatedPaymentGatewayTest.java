package com.bookworm.bookstore.payment.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** UT-PAY-01 (BR-PAY-1). */
class SimulatedPaymentGatewayTest {

    private final SimulatedPaymentGateway gateway = new SimulatedPaymentGateway();

    @Test
    void testCardSucceeds() {
        assertThat(gateway.chargeCard("4111111111111111")).isEqualTo(GatewayResult.approved());
        assertThat(gateway.chargeCard("5555555555554444").success()).isTrue();
    }

    @Test
    void cardsEndingIn0002AreDeclined() {
        GatewayResult result = gateway.chargeCard("4000000000000002");
        assertThat(result.success()).isFalse();
        assertThat(result.failureReason()).isEqualTo("Card declined by issuer");
        assertThat(gateway.chargeCard("5105105105100002").success()).isFalse();
    }

    @Test
    void upiStartingWithFailIsDeclined() {
        assertThat(gateway.chargeUpi("fail@upi"))
                .isEqualTo(GatewayResult.declined("UPI request declined"));
        assertThat(gateway.chargeUpi("FAILURE.case@okaxis").success()).isFalse();
    }

    @Test
    void otherUpiIdsSucceed() {
        assertThat(gateway.chargeUpi("riya@okaxis").success()).isTrue();
        assertThat(gateway.chargeUpi("notfail@ybl").success()).isTrue();
    }
}
