package com.bookworm.bookstore.common.pricing;

import com.bookworm.bookstore.catalog.domain.Book;
import com.bookworm.bookstore.catalog.domain.BookFormat;
import com.bookworm.bookstore.shipping.domain.ShippingZone;
import com.bookworm.bookstore.support.MutableClock;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class DeliveryEstimatorTest {

    private final DeliveryEstimator estimator = new DeliveryEstimator(new MutableClock()); // Mon 2026-12-07 IST

    @Test
    void zones() {
        assertThat(estimator.resolveZone("560034", "560001", false)).isEqualTo(ShippingZone.LOCAL);
        assertThat(estimator.resolveZone("562101", "560001", false)).isEqualTo(ShippingZone.REGIONAL);
        assertThat(estimator.resolveZone("400001", "560001", false)).isEqualTo(ShippingZone.NATIONAL);
        assertThat(estimator.resolveZone(null, "560001", false)).isEqualTo(ShippingZone.REGIONAL);
        assertThat(estimator.resolveZone("400001", "560001", true)).isEqualTo(ShippingZone.DIGITAL);
    }

    @Test
    void extraDays() {
        assertThat(estimator.extraDays(ShippingZone.LOCAL)).isZero();
        assertThat(estimator.extraDays(ShippingZone.REGIONAL)).isEqualTo(1);
        assertThat(estimator.extraDays(ShippingZone.NATIONAL)).isEqualTo(2);
        assertThat(estimator.extraDays(ShippingZone.DIGITAL)).isZero();
    }

    @Test
    void estimates() {
        assertThat(estimator.estimate(2, ShippingZone.LOCAL)).isEqualTo(LocalDate.of(2026, 12, 9));
        assertThat(estimator.estimate(2, ShippingZone.NATIONAL)).isEqualTo(LocalDate.of(2026, 12, 11));
        assertThat(estimator.estimate(3, ShippingZone.NATIONAL)).isEqualTo(LocalDate.of(2026, 12, 12));
        // 4 + 2 = Sun 2026-12-13 → Mon 2026-12-14
        assertThat(estimator.estimate(4, ShippingZone.NATIONAL)).isEqualTo(LocalDate.of(2026, 12, 14));
        assertThat(estimator.estimate(5, ShippingZone.DIGITAL)).isEqualTo(LocalDate.of(2026, 12, 7));
    }

    @Test
    void bookEstimateAssumesRegional() {
        Book joy = new Book();
        joy.setFormat(BookFormat.PAPERBACK);
        joy.setDeliveryDays(2);
        assertThat(estimator.estimateForBook(joy)).isEqualTo(LocalDate.of(2026, 12, 10));
        Book ebook = new Book();
        ebook.setFormat(BookFormat.EBOOK);
        ebook.setDeliveryDays(0);
        assertThat(estimator.estimateForBook(ebook)).isEqualTo(LocalDate.of(2026, 12, 7));
    }
}
