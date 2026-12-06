package com.bookworm.bookstore.common.util;

/** Card / UPI masking and validation helpers (BR-PAY-3, NFR-02). Never log the raw inputs. */
public final class MaskingUtil {

    private MaskingUtil() {
    }

    /** Removes spaces and dashes. */
    public static String digitsOnly(String cardNumber) {
        return cardNumber == null ? "" : cardNumber.replaceAll("[\\s-]", "");
    }

    /** {@code "4111111111111111" → "XXXX-XXXX-XXXX-1111"}. */
    public static String maskCard(String cardNumber) {
        return "XXXX-XXXX-XXXX-" + last4(cardNumber);
    }

    public static String last4(String cardNumber) {
        String d = digitsOnly(cardNumber);
        return d.length() <= 4 ? d : d.substring(d.length() - 4);
    }

    /** {@code "riya@okaxis" → "ri****@okaxis"}. */
    public static String maskUpi(String upiId) {
        if (upiId == null) {
            return null;
        }
        int at = upiId.indexOf('@');
        String name = at >= 0 ? upiId.substring(0, at) : upiId;
        String handle = at >= 0 ? upiId.substring(at) : "";
        String visible = name.length() >= 2 ? name.substring(0, 2) : name;
        return visible + "****" + handle;
    }

    /** First digit: 4 VISA, 5 MASTERCARD, 6 RUPAY, 3 AMEX, else OTHER. */
    public static String cardNetwork(String cardNumber) {
        String d = digitsOnly(cardNumber);
        if (d.isEmpty()) {
            return "OTHER";
        }
        return switch (d.charAt(0)) {
            case '4' -> "VISA";
            case '5' -> "MASTERCARD";
            case '6' -> "RUPAY";
            case '3' -> "AMEX";
            default -> "OTHER";
        };
    }

    /** Luhn checksum; false for empty or non-digit input (spaces/dashes are ignored). */
    public static boolean luhnValid(String cardNumber) {
        String d = digitsOnly(cardNumber);
        if (d.length() < 2 || !d.chars().allMatch(Character::isDigit)) {
            return false;
        }
        int sum = 0;
        boolean dbl = false;
        for (int i = d.length() - 1; i >= 0; i--) {
            int n = d.charAt(i) - '0';
            if (dbl) {
                n *= 2;
                if (n > 9) {
                    n -= 9;
                }
            }
            sum += n;
            dbl = !dbl;
        }
        return sum % 10 == 0;
    }
}
