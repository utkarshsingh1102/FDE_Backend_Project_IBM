package com.bookworm.bookstore.review.service;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** BR-REV-2: incremental rating maintenance (seeded ratings are history, so they are never recomputed). */
@Component
public class RatingCalculator {

    private static final BigDecimal FIVE = BigDecimal.valueOf(5);

    public record Rating(BigDecimal average, int count) {
    }

    public Rating onCreate(BigDecimal avg, int count, int rating) {
        int n = count + 1;
        return of(total(avg, count).add(BigDecimal.valueOf(rating)), n);
    }

    public Rating onUpdate(BigDecimal avg, int count, int oldRating, int newRating) {
        if (count <= 0) {
            return of(BigDecimal.valueOf(newRating), 1);
        }
        return of(total(avg, count).subtract(BigDecimal.valueOf(oldRating)).add(BigDecimal.valueOf(newRating)), count);
    }

    public Rating onDelete(BigDecimal avg, int count, int rating) {
        int n = Math.max(0, count - 1);
        if (n == 0) {
            return new Rating(BigDecimal.ZERO.setScale(2), 0);
        }
        return of(total(avg, count).subtract(BigDecimal.valueOf(rating)), n);
    }

    private static BigDecimal total(BigDecimal avg, int count) {
        return (avg == null ? BigDecimal.ZERO : avg).multiply(BigDecimal.valueOf(count));
    }

    private static Rating of(BigDecimal sum, int n) {
        BigDecimal avg = sum.divide(BigDecimal.valueOf(n), 2, RoundingMode.HALF_UP);
        if (avg.signum() < 0) {
            avg = BigDecimal.ZERO.setScale(2);
        } else if (avg.compareTo(FIVE) > 0) {
            avg = FIVE.setScale(2);
        }
        return new Rating(avg, n);
    }
}
