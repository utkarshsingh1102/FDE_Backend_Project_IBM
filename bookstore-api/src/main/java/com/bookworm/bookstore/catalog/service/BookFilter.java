package com.bookworm.bookstore.catalog.service;

import com.bookworm.bookstore.catalog.domain.BookFormat;

import java.math.BigDecimal;
import java.util.Collection;

/** Filter criteria for {@link BookSearchQuery}. All fields optional (null = no restriction). */
public record BookFilter(String q, Collection<Long> categoryIds, Long authorId, Long publisherId, String language,
                         Collection<BookFormat> formats, BigDecimal minPrice, BigDecimal maxPrice,
                         BigDecimal minRating, Boolean inStock) {

    public static BookFilter none() {
        return new BookFilter(null, null, null, null, null, null, null, null, null, null);
    }

    public static BookFilter ofAuthor(Long authorId) {
        return new BookFilter(null, null, authorId, null, null, null, null, null, null, null);
    }

    public static BookFilter ofPublisher(Long publisherId) {
        return new BookFilter(null, null, null, publisherId, null, null, null, null, null, null);
    }
}
