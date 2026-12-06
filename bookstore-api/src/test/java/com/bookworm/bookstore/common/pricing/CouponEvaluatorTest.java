package com.bookworm.bookstore.common.pricing;

import com.bookworm.bookstore.common.exception.BusinessRuleException;
import com.bookworm.bookstore.common.exception.ErrorCode;
import com.bookworm.bookstore.coupon.domain.Coupon;
import com.bookworm.bookstore.coupon.domain.DiscountType;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CouponEvaluatorTest {

    private static final Instant NOW = Instant.parse("2026-12-07T04:30:00Z");
    private final CouponEvaluator evaluator = new CouponEvaluator();

    private static Coupon coupon(DiscountType type, String value, String max, String min) {
        Coupon c = new Coupon();
        c.setCode("TEST" + type);
        c.setDescription("test");
        c.setDiscountType(type);
        c.setDiscountValue(new BigDecimal(value));
        c.setMaxDiscount(max == null ? null : new BigDecimal(max));
        c.setMinOrderAmount(new BigDecimal(min));
        c.setValidFrom(Instant.parse("2026-01-01T00:00:00Z"));
        c.setValidTo(Instant.parse("2027-12-31T23:59:59Z"));
        c.setActive(true);
        return c;
    }

    @Test
    void flatCouponAtAndBelowMinimum() {
        Coupon welcome = coupon(DiscountType.FLAT, "100.00", null, "499.00");
        CouponEvaluation ok = evaluator.evaluate(welcome, new BigDecimal("548.00"), 0, NOW);
        assertThat(ok.valid()).isTrue();
        assertThat(ok.discount()).isEqualTo(new BigDecimal("100.00"));
        assertThat(ok.reasonCode()).isNull();

        CouponEvaluation low = evaluator.evaluate(welcome, new BigDecimal("498.99"), 0, NOW);
        assertThat(low.valid()).isFalse();
        assertThat(low.reasonCode()).isEqualTo("COUPON_MIN_ORDER_NOT_MET");
        assertThat(low.discount()).isEqualTo(new BigDecimal("0.00"));
    }

    @Test
    void percentCouponIsCappedAndNeverAboveSubtotal() {
        Coupon read10 = coupon(DiscountType.PERCENT, "10", "150.00", "299.00");
        assertThat(evaluator.evaluate(read10, new BigDecimal("2000.00"), 0, NOW).discount())
                .isEqualTo(new BigDecimal("150.00"));
        assertThat(evaluator.evaluate(read10, new BigDecimal("548.00"), 0, NOW).discount())
                .isEqualTo(new BigDecimal("54.80"));
        assertThat(evaluator.evaluate(read10, new BigDecimal("333.35"), 0, NOW).discount())
                .isEqualTo(new BigDecimal("33.34"));

        Coupon hundredPercent = coupon(DiscountType.PERCENT, "100", null, "0");
        assertThat(evaluator.evaluate(hundredPercent, new BigDecimal("50.00"), 0, NOW).discount())
                .isEqualTo(new BigDecimal("50.00"));
        Coupon flatBig = coupon(DiscountType.FLAT, "500.00", null, "0");
        assertThat(evaluator.evaluate(flatBig, new BigDecimal("149.00"), 0, NOW).discount())
                .isEqualTo(new BigDecimal("149.00"));
    }

    @Test
    void unknownOrInactiveIsInvalid() {
        assertThat(evaluator.evaluate(null, new BigDecimal("548.00"), 0, NOW).reasonCode())
                .isEqualTo("COUPON_INVALID");
        Coupon inactive = coupon(DiscountType.FLAT, "100.00", null, "0");
        inactive.setActive(false);
        assertThat(evaluator.evaluate(inactive, new BigDecimal("548.00"), 0, NOW).reasonCode())
                .isEqualTo("COUPON_INVALID");
    }

    @Test
    void outsideValidityIsExpired() {
        Coupon c = coupon(DiscountType.FLAT, "50.00", null, "0");
        assertThat(evaluator.evaluate(c, new BigDecimal("548.00"), 0, Instant.parse("2025-12-31T23:59:59Z"))
                .reasonCode()).isEqualTo("COUPON_EXPIRED");
        assertThat(evaluator.evaluate(c, new BigDecimal("548.00"), 0, Instant.parse("2028-01-01T00:00:00Z"))
                .reasonCode()).isEqualTo("COUPON_EXPIRED");
    }

    @Test
    void usageLimits() {
        Coupon c = coupon(DiscountType.PERCENT, "20", "300.00", "999.00");
        c.setUsageLimit(500);
        c.setUsedCount(500);
        assertThat(evaluator.evaluate(c, new BigDecimal("1000.00"), 0, NOW).reasonCode())
                .isEqualTo("COUPON_USAGE_EXCEEDED");

        c.setUsedCount(10);
        c.setPerUserLimit(2);
        assertThat(evaluator.evaluate(c, new BigDecimal("1000.00"), 1, NOW).valid()).isTrue();
        assertThat(evaluator.evaluate(c, new BigDecimal("1000.00"), 2, NOW).reasonCode())
                .isEqualTo("COUPON_USAGE_EXCEEDED");
    }

    @Test
    void requireDiscountThrowsBusinessRuleException() {
        Coupon welcome = coupon(DiscountType.FLAT, "100.00", null, "499.00");
        assertThat(evaluator.requireDiscount(welcome, new BigDecimal("548.00"), 0, NOW))
                .isEqualTo(new BigDecimal("100.00"));
        assertThatThrownBy(() -> evaluator.requireDiscount(welcome, new BigDecimal("149.00"), 0, NOW))
                .isInstanceOf(BusinessRuleException.class)
                .extracting(e -> ((BusinessRuleException) e).getCode())
                .isEqualTo(ErrorCode.COUPON_MIN_ORDER_NOT_MET);
    }
}
