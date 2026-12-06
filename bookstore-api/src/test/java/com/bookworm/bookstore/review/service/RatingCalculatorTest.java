package com.bookworm.bookstore.review.service;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

/** UT-REV-01: BR-REV-2 incremental rating formulas. */
class RatingCalculatorTest {

    private final RatingCalculator calculator = new RatingCalculator();

    @Test
    void createAddsToRunningAverage() {
        RatingCalculator.Rating r = calculator.onCreate(new BigDecimal("4.80"), 96, 1);
        assertThat(r.average()).isEqualByComparingTo("4.76");
        assertThat(r.count()).isEqualTo(97);
    }

    @Test
    void deleteRestoresPreviousAverage() {
        RatingCalculator.Rating r = calculator.onDelete(new BigDecimal("4.76"), 97, 1);
        assertThat(r.average()).isEqualByComparingTo("4.80");
        assertThat(r.count()).isEqualTo(96);
    }

    @Test
    void updateReplacesOldRating() {
        // (4.80*96 - 1 + 5) / 96 = 4.8416... -> 4.84
        RatingCalculator.Rating r = calculator.onUpdate(new BigDecimal("4.80"), 96, 1, 5);
        assertThat(r.average()).isEqualByComparingTo("4.84");
        assertThat(r.count()).isEqualTo(96);
    }

    @Test
    void deletingLastReviewResetsToZero() {
        RatingCalculator.Rating r = calculator.onDelete(new BigDecimal("5.00"), 1, 5);
        assertThat(r.average()).isEqualByComparingTo("0.00");
        assertThat(r.count()).isZero();
    }

    @Test
    void firstReviewOnUnratedBook() {
        RatingCalculator.Rating r = calculator.onCreate(new BigDecimal("0.00"), 0, 4);
        assertThat(r.average()).isEqualByComparingTo("4.00");
        assertThat(r.count()).isEqualTo(1);
    }

    @Test
    void averageIsClampedToRange() {
        assertThat(calculator.onDelete(new BigDecimal("1.00"), 3, 5).average()).isEqualByComparingTo("0.00");
        assertThat(calculator.onUpdate(new BigDecimal("5.00"), 2, 1, 5).average()).isLessThanOrEqualTo(new BigDecimal("5"));
    }
}
