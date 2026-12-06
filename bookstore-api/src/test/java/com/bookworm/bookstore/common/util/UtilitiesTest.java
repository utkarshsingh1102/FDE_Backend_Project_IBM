package com.bookworm.bookstore.common.util;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class UtilitiesTest {

    @Test
    void luhn() {
        assertThat(MaskingUtil.luhnValid("4111111111111111")).isTrue();
        assertThat(MaskingUtil.luhnValid("4000000000000002")).isTrue();
        assertThat(MaskingUtil.luhnValid("5555555555554444")).isTrue();
        assertThat(MaskingUtil.luhnValid("4111 1111 1111 1111")).isTrue();
        assertThat(MaskingUtil.luhnValid("4111111111111112")).isFalse();
        assertThat(MaskingUtil.luhnValid("41111111abcd1111")).isFalse();
        assertThat(MaskingUtil.luhnValid("")).isFalse();
        assertThat(MaskingUtil.luhnValid(null)).isFalse();
    }

    @Test
    void masking() {
        assertThat(MaskingUtil.maskCard("4111111111111111")).isEqualTo("XXXX-XXXX-XXXX-1111");
        assertThat(MaskingUtil.last4("4111111111111111")).isEqualTo("1111");
        assertThat(MaskingUtil.maskUpi("riya@okaxis")).isEqualTo("ri****@okaxis");
        assertThat(MaskingUtil.cardNetwork("4111111111111111")).isEqualTo("VISA");
        assertThat(MaskingUtil.cardNetwork("5555555555554444")).isEqualTo("MASTERCARD");
        assertThat(MaskingUtil.cardNetwork("6521000000000000")).isEqualTo("RUPAY");
        assertThat(MaskingUtil.cardNetwork("378282246310005")).isEqualTo("AMEX");
        assertThat(MaskingUtil.cardNetwork("9999000000000000")).isEqualTo("OTHER");
    }

    @Test
    void references() {
        assertThat(ReferenceGenerator.orderNumber(LocalDate.of(2026, 12, 7))).matches("BW-20261207-[A-Z0-9]{6}");
        assertThat(ReferenceGenerator.transactionRef()).matches("TXN[A-Z0-9]{12}");
        assertThat(ReferenceGenerator.refundRef()).matches("RFD[A-Z0-9]{12}");
        assertThat(ReferenceGenerator.trackingNumber()).matches("BWTRK\\d{10}");
    }

    @Test
    void slugs() {
        assertThat(SlugUtil.slugify("The Art of Focus")).isEqualTo("the-art-of-focus");
        assertThat(SlugUtil.slugify("The Art of Focus - Collector's Edition"))
                .isEqualTo("the-art-of-focus-collectors-edition");
        assertThat(SlugUtil.slugify("  Café & Crème!! ")).isEqualTo("cafe-creme");
        assertThat(SlugUtil.slugify("Self-help")).isEqualTo("self-help");
    }

    @Test
    void money() {
        assertThat(MoneyUtil.scale(new BigDecimal("19.905"))).isEqualTo(new BigDecimal("19.91"));
        assertThat(MoneyUtil.scale(null)).isEqualTo(new BigDecimal("0.00"));
        assertThat(MoneyUtil.percentOf(new BigDecimal("398.00"), new BigDecimal("5.00")))
                .isEqualTo(new BigDecimal("19.90"));
    }
}
