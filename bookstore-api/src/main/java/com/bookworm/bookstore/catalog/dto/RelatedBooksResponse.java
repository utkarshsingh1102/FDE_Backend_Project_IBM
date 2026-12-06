package com.bookworm.bookstore.catalog.dto;

import com.bookworm.bookstore.common.dto.BookSummaryResponse;

import java.util.List;

/** openapi {@code RelatedBooks}. */
public record RelatedBooksResponse(List<BookSummaryResponse> relatedReads, List<BookSummaryResponse> upSell,
                                   List<BookSummaryResponse> crossSell) {
}
