package com.bookworm.bookstore.common.pricing;

import com.bookworm.bookstore.catalog.domain.BookFormat;
import com.bookworm.bookstore.common.exception.BusinessRuleException;
import com.bookworm.bookstore.common.exception.ErrorCode;
import com.bookworm.bookstore.shipping.domain.ShippingZone;
import com.bookworm.bookstore.support.TestPolicies;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PricingCalculatorTest {

    private final PricingCalculator calculator = new PricingCalculator();
    private final StorePolicySnapshot policy = TestPolicies.defaultPolicy();

    private static PricingLine line(String price, int qty, BookFormat format) {
        return new PricingLine(new BigDecimal(price), qty, format, 2);
    }

    private static final PricingLine JOY = line("149.00", 1, BookFormat.PAPERBACK);
    private static final PricingLine FOCUS = line("399.00", 1, BookFormat.PAPERBACK);

    @Test
    void workedExampleOfRequirementsSection5() {
        PriceBreakdown b = calculator.calculate(List.of(JOY, FOCUS), "WELCOME100", new BigDecimal("100.00"),
                50, 200, ShippingZone.LOCAL, policy);

        assertThat(b.itemCount()).isEqualTo(2);
        assertThat(b.subtotal()).isEqualTo(new BigDecimal("548.00"));
        assertThat(b.couponCode()).isEqualTo("WELCOME100");
        assertThat(b.couponDiscount()).isEqualTo(new BigDecimal("100.00"));
        assertThat(b.pointsRedeemed()).isEqualTo(50);
        assertThat(b.pointsDiscount()).isEqualTo(new BigDecimal("50.00"));
        assertThat(b.taxableAmount()).isEqualTo(new BigDecimal("398.00"));
        assertThat(b.taxRatePercent()).isEqualTo(new BigDecimal("5.00"));
        assertThat(b.taxAmount()).isEqualTo(new BigDecimal("19.90"));
        assertThat(b.deliveryCharge()).isEqualTo(new BigDecimal("0.00"));
        assertThat(b.freeDeliveryApplied()).isTrue();
        assertThat(b.amountToFreeDelivery()).isEqualTo(new BigDecimal("0.00"));
        assertThat(b.totalAmount()).isEqualTo(new BigDecimal("417.90"));
        assertThat(b.pointsToEarn()).isEqualTo(4);
        assertThat(b.maxRedeemablePoints()).isEqualTo(89);
    }

    @Test
    void cartViewWithoutCouponOrPoints() {
        PriceBreakdown b = calculator.calculate(List.of(JOY, FOCUS), null, null, 0, 0, null, policy);

        assertThat(b.subtotal()).isEqualTo(new BigDecimal("548.00"));
        assertThat(b.taxAmount()).isEqualTo(new BigDecimal("27.40"));
        assertThat(b.deliveryCharge()).isEqualTo(new BigDecimal("0.00"));
        assertThat(b.totalAmount()).isEqualTo(new BigDecimal("575.40"));
        assertThat(b.couponCode()).isNull();
        assertThat(b.maxRedeemablePoints()).isZero();
    }

    @Test
    void belowThresholdChargesZoneDelivery() {
        PriceBreakdown local = calculator.calculate(List.of(JOY), null, null, 0, 0, ShippingZone.LOCAL, policy);
        assertThat(local.deliveryCharge()).isEqualTo(new BigDecimal("30.00"));
        assertThat(local.taxAmount()).isEqualTo(new BigDecimal("7.45"));
        assertThat(local.totalAmount()).isEqualTo(new BigDecimal("186.45"));
        assertThat(local.freeDeliveryApplied()).isFalse();
        assertThat(local.amountToFreeDelivery()).isEqualTo(new BigDecimal("350.00"));
        assertThat(local.pointsToEarn()).isEqualTo(1);

        assertThat(calculator.calculate(List.of(JOY), null, null, 0, 0, null, policy).deliveryCharge())
                .isEqualTo(new BigDecimal("50.00"));
        assertThat(calculator.calculate(List.of(JOY), null, null, 0, 0, ShippingZone.NATIONAL, policy)
                .deliveryCharge()).isEqualTo(new BigDecimal("80.00"));
    }

    @Test
    void ebookOnlyOrderHasNoDelivery() {
        PriceBreakdown b = calculator.calculate(List.of(line("99.00", 1, BookFormat.EBOOK)), null, null, 0, 0,
                ShippingZone.NATIONAL, policy);
        assertThat(b.deliveryCharge()).isEqualTo(new BigDecimal("0.00"));
        assertThat(b.freeDeliveryApplied()).isFalse();
        assertThat(b.amountToFreeDelivery()).isEqualTo(new BigDecimal("0.00"));
        assertThat(b.totalAmount()).isEqualTo(new BigDecimal("103.95"));
    }

    @Test
    void emptyLinesGiveZeroBreakdown() {
        PriceBreakdown b = calculator.calculate(List.of(), null, null, 0, 0, null, policy);
        assertThat(b.itemCount()).isZero();
        assertThat(b.totalAmount()).isEqualTo(new BigDecimal("0.00"));
        assertThat(b.deliveryCharge()).isEqualTo(new BigDecimal("0.00"));
    }

    @Test
    void couponDiscountNeverExceedsSubtotal() {
        PriceBreakdown b = calculator.calculate(List.of(JOY), "BIG", new BigDecimal("500.00"), 0, 0,
                ShippingZone.LOCAL, policy);
        assertThat(b.couponDiscount()).isEqualTo(new BigDecimal("149.00"));
        assertThat(b.taxableAmount()).isEqualTo(new BigDecimal("0.00"));
    }

    @Test
    void redeemingAboveLimitIsRejected() {
        assertThatThrownBy(() -> calculator.calculate(List.of(JOY, FOCUS), "WELCOME100", new BigDecimal("100.00"),
                90, 200, ShippingZone.LOCAL, policy))
                .isInstanceOf(BusinessRuleException.class)
                .extracting(e -> ((BusinessRuleException) e).getCode())
                .isEqualTo(ErrorCode.POINTS_REDEEM_LIMIT_EXCEEDED);
    }

    @Test
    void redeemingMoreThanAvailableIsRejected() {
        assertThatThrownBy(() -> calculator.calculate(List.of(JOY, FOCUS), null, null, 50, 10,
                ShippingZone.LOCAL, policy))
                .isInstanceOf(BusinessRuleException.class)
                .extracting(e -> ((BusinessRuleException) e).getCode())
                .isEqualTo(ErrorCode.POINTS_INSUFFICIENT);
    }

    @Test
    void helperMethods() {
        assertThat(calculator.maxRedeemablePoints(new BigDecimal("548.00"), new BigDecimal("100.00"), policy))
                .isEqualTo(89);
        assertThat(calculator.maxRedeemablePoints(new BigDecimal("100.00"), new BigDecimal("100.00"), policy))
                .isZero();
        assertThat(calculator.pointsToEarn(new BigDecimal("417.90"), policy)).isEqualTo(4);
        assertThat(calculator.pointsToEarn(new BigDecimal("99.99"), policy)).isZero();
        assertThat(calculator.deliveryCharge(new BigDecimal("499.00"), false, ShippingZone.NATIONAL, policy))
                .isEqualTo(new BigDecimal("0.00"));
        assertThat(calculator.deliveryCharge(new BigDecimal("498.99"), false, ShippingZone.NATIONAL, policy))
                .isEqualTo(new BigDecimal("80.00"));
        assertThat(calculator.deliveryCharge(new BigDecimal("10.00"), true, ShippingZone.NATIONAL, policy))
                .isEqualTo(new BigDecimal("0.00"));
    }
}
