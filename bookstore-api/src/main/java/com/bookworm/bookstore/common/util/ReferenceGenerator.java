package com.bookworm.bookstore.common.util;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/** Random business references (SecureRandom). Callers must check uniqueness and regenerate on collision. */
public final class ReferenceGenerator {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String ALNUM = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
    private static final String DIGITS = "0123456789";
    private static final DateTimeFormatter BASIC_DATE = DateTimeFormatter.ofPattern("yyyyMMdd");

    private ReferenceGenerator() {
    }

    /** {@code BW-yyyyMMdd-XXXXXX} (6 × [A-Z0-9]). */
    public static String orderNumber(LocalDate date) {
        return "BW-" + BASIC_DATE.format(date) + "-" + random(ALNUM, 6);
    }

    /** {@code TXN} + 12 × [A-Z0-9]. */
    public static String transactionRef() {
        return "TXN" + random(ALNUM, 12);
    }

    /** {@code RFD} + 12 × [A-Z0-9]. */
    public static String refundRef() {
        return "RFD" + random(ALNUM, 12);
    }

    /** {@code BWTRK} + 10 digits. */
    public static String trackingNumber() {
        return "BWTRK" + random(DIGITS, 10);
    }

    private static String random(String alphabet, int length) {
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append(alphabet.charAt(RANDOM.nextInt(alphabet.length())));
        }
        return sb.toString();
    }
}
