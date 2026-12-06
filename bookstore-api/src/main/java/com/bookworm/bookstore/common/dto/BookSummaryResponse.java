package com.bookworm.bookstore.common.dto;

import com.bookworm.bookstore.catalog.domain.BookFormat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** openapi {@code BookSummary}. Build with {@code BookMapper.toSummary}. */
public record BookSummaryResponse(Long id, String title, String slug, AuthorRef author, String shortDescription,
                                  BookFormat format, String language, BigDecimal price, String coverFrontUrl,
                                  List<CategoryRef> tags, BigDecimal ratingAverage, int ratingCount, boolean inStock,
                                  LocalDate estimatedDeliveryDate) {
}
