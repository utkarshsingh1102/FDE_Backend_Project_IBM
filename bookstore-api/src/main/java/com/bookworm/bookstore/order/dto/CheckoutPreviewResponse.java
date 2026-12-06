package com.bookworm.bookstore.order.dto;

import com.bookworm.bookstore.catalog.domain.BookFormat;
import com.bookworm.bookstore.common.dto.PriceSummaryResponse;
import com.bookworm.bookstore.shipping.domain.ShippingZone;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** openapi {@code CheckoutPreview}. */
public record CheckoutPreviewResponse(List<Item> items, PriceSummaryResponse priceSummary,
                                      ShippingAddressResponse shippingAddress, ShippingZone shippingZone,
                                      LocalDate estimatedDeliveryDate, int availablePoints, int maxRedeemablePoints) {

    /** openapi {@code CartItem} as seen at checkout. */
    public record Item(Long bookId, String title, String authorName, String coverUrl, BookFormat format,
                       BigDecimal unitPrice, int quantity, BigDecimal lineTotal, boolean inStock,
                       int availableQuantity, LocalDate estimatedDeliveryDate) {
    }
}
