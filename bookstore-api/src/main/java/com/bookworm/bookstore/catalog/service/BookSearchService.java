package com.bookworm.bookstore.catalog.service;

import com.bookworm.bookstore.catalog.domain.Book;
import com.bookworm.bookstore.catalog.domain.BookFormat;
import com.bookworm.bookstore.common.access.BookAccessGuard;
import com.bookworm.bookstore.common.dto.BookSummaryResponse;
import com.bookworm.bookstore.common.dto.FieldErrorResponse;
import com.bookworm.bookstore.common.exception.RequestValidationException;
import com.bookworm.bookstore.common.mapper.BookMapper;
import com.bookworm.bookstore.common.web.PageRequests;
import com.bookworm.bookstore.common.web.PageResponse;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** {@code GET /books}: validates the query parameters, resolves the category subtree and runs the search (FR-11). */
@Service
public class BookSearchService {

    private static final BigDecimal FIVE = BigDecimal.valueOf(5);

    private final BookSearchQuery searchQuery;
    private final CategoryService categoryService;
    private final BookAccessGuard accessGuard;
    private final BookMapper bookMapper;

    public BookSearchService(BookSearchQuery searchQuery, CategoryService categoryService,
                             BookAccessGuard accessGuard, BookMapper bookMapper) {
        this.searchQuery = searchQuery;
        this.categoryService = categoryService;
        this.accessGuard = accessGuard;
        this.bookMapper = bookMapper;
    }

    @Transactional(readOnly = true)
    public PageResponse<BookSummaryResponse> search(String q, String category, Long authorId, Long publisherId,
                                                    String language, List<BookFormat> formats, BigDecimal minPrice,
                                                    BigDecimal maxPrice, BigDecimal minRating, Boolean inStock,
                                                    String sort, Integer page, Integer size) {
        List<FieldErrorResponse> errors = new ArrayList<>();
        if (q != null && q.length() > 100) {
            errors.add(new FieldErrorResponse("q", "must be at most 100 characters"));
        }
        if (minPrice != null && minPrice.signum() < 0) {
            errors.add(new FieldErrorResponse("minPrice", "must not be negative"));
        }
        if (maxPrice != null && maxPrice.signum() < 0) {
            errors.add(new FieldErrorResponse("maxPrice", "must not be negative"));
        }
        if (minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0) {
            errors.add(new FieldErrorResponse("minPrice", "must not be greater than maxPrice"));
        }
        if (minRating != null && (minRating.signum() < 0 || minRating.compareTo(FIVE) > 0)) {
            errors.add(new FieldErrorResponse("minRating", "must be between 0 and 5"));
        }
        if (!errors.isEmpty()) {
            throw new RequestValidationException(errors);
        }
        BookSort bookSort = BookSort.parse(sort);

        Set<Long> categoryIds = category == null || category.isBlank() ? null
                : categoryService.idsWithDescendants(category.trim());
        BookFilter filter = new BookFilter(q, categoryIds, authorId, publisherId, language, formats, minPrice,
                maxPrice, minRating, inStock);
        Page<Book> result = searchQuery.search(filter, bookSort, accessGuard.visibleCatalogTypes(),
                PageRequests.of(page, size));
        return PageResponse.from(result, bookMapper::toSummary);
    }
}
