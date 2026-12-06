package com.bookworm.bookstore.common.dto;

import com.bookworm.bookstore.catalog.domain.BookFormat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** openapi {@code BookDetail} (= BookSummary fields + detail fields, flat). Build with {@code BookMapper.toDetail}. */
public record BookDetailResponse(Long id, String title, String slug, AuthorRef author, String shortDescription,
                                 BookFormat format, String language, BigDecimal price, String coverFrontUrl,
                                 List<CategoryRef> tags, BigDecimal ratingAverage, int ratingCount, boolean inStock,
                                 LocalDate estimatedDeliveryDate,
                                 String isbn, String description, PublisherRef publisher, String authorBio,
                                 String authorPhotoUrl, CategoryRef primaryCategory, List<CategoryRef> breadcrumb,
                                 Integer pageCount, int stockQuantity, int copiesSold, LocalDate publishedDate,
                                 String coverBackUrl, int deliveryDays, Long catalogId, boolean membersOnly,
                                 boolean active) {
}
