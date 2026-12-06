package com.bookworm.bookstore.common.pricing;

import com.bookworm.bookstore.catalog.domain.Book;
import com.bookworm.bookstore.catalog.domain.BookFormat;
import com.bookworm.bookstore.shipping.domain.ShippingZone;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;

/** BR-SHP-1 (zone) and BR-SHP-2 (ETA). Dates are Asia/Kolkata business dates from the injected {@link Clock}. */
@Component
public class DeliveryEstimator {

    private final Clock clock;

    public DeliveryEstimator(Clock clock) {
        this.clock = clock;
    }

    /** allDigital → DIGITAL; null/blank pincode → REGIONAL; same 3-digit prefix → LOCAL; same first digit → REGIONAL; else NATIONAL. */
    public ShippingZone resolveZone(String pincode, String warehousePincode, boolean allDigital) {
        if (allDigital) {
            return ShippingZone.DIGITAL;
        }
        if (pincode == null || pincode.isBlank() || warehousePincode == null || warehousePincode.length() < 3
                || pincode.length() < 3) {
            return ShippingZone.REGIONAL;
        }
        String p = pincode.trim();
        if (p.substring(0, 3).equals(warehousePincode.substring(0, 3))) {
            return ShippingZone.LOCAL;
        }
        if (p.charAt(0) == warehousePincode.charAt(0)) {
            return ShippingZone.REGIONAL;
        }
        return ShippingZone.NATIONAL;
    }

    /** LOCAL 0, REGIONAL 1, NATIONAL 2, DIGITAL 0. */
    public int extraDays(ShippingZone zone) {
        if (zone == null) {
            return 1;
        }
        return switch (zone) {
            case LOCAL, DIGITAL -> 0;
            case REGIONAL -> 1;
            case NATIONAL -> 2;
        };
    }

    /** today + maxDeliveryDays + extraDays(zone); Sunday → Monday; DIGITAL → today. */
    public LocalDate estimate(int maxDeliveryDays, ShippingZone zone) {
        LocalDate today = LocalDate.now(clock);
        if (zone == ShippingZone.DIGITAL) {
            return today;
        }
        LocalDate eta = today.plusDays((long) Math.max(0, maxDeliveryDays) + extraDays(zone));
        return eta.getDayOfWeek() == DayOfWeek.SUNDAY ? eta.plusDays(1) : eta;
    }

    /** Book cards / PDP: REGIONAL assumption; eBooks → today. */
    public LocalDate estimateForBook(Book book) {
        if (book.getFormat() == BookFormat.EBOOK) {
            return LocalDate.now(clock);
        }
        return estimate(book.getDeliveryDays(), ShippingZone.REGIONAL);
    }
}
