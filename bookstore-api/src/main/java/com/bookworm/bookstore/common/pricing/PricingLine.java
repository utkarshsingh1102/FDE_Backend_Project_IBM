package com.bookworm.bookstore.common.pricing;

import com.bookworm.bookstore.catalog.domain.BookFormat;

import java.math.BigDecimal;

/** One cart/order line as input to {@link PricingCalculator}. */
public record PricingLine(BigDecimal unitPrice, int quantity, BookFormat format, int deliveryDays) {
}
