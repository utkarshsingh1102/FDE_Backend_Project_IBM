package com.bookworm.bookstore.common.util;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** INR amounts: 2 decimals, HALF_UP. */
public final class MoneyUtil {

    public static final BigDecimal ZERO = new BigDecimal("0.00");
    public static final BigDecimal HUNDRED = new BigDecimal("100");

    private MoneyUtil() {
    }

    public static BigDecimal scale(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP);
    }

    /** {@code value × percent / 100}, scaled. */
    public static BigDecimal percentOf(BigDecimal value, BigDecimal percent) {
        return scale(value.multiply(percent).divide(HUNDRED, 10, RoundingMode.HALF_UP));
    }
}
