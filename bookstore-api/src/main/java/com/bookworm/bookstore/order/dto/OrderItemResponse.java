package com.bookworm.bookstore.order.dto;

import com.bookworm.bookstore.catalog.domain.BookFormat;
import com.bookworm.bookstore.order.domain.OrderItem;

import java.math.BigDecimal;

/** openapi {@code OrderItem} (snapshot taken at placement). */
public record OrderItemResponse(Long bookId, String title, String authorName, BookFormat format, String coverUrl,
                                BigDecimal unitPrice, int quantity, BigDecimal lineTotal) {

    public static OrderItemResponse from(OrderItem i) {
        return new OrderItemResponse(i.getBook().getId(), i.getTitle(), i.getAuthorName(), i.getFormat(),
                i.getCoverUrl(), i.getUnitPrice(), i.getQuantity(), i.getLineTotal());
    }
}
