package com.bookworm.bookstore.catalog.web;

import com.bookworm.bookstore.catalog.domain.BookFormat;
import com.bookworm.bookstore.catalog.dto.RelatedBooksResponse;
import com.bookworm.bookstore.catalog.service.BookQueryService;
import com.bookworm.bookstore.catalog.service.BookSearchService;
import com.bookworm.bookstore.catalog.service.RelatedBooksService;
import com.bookworm.bookstore.common.dto.BookDetailResponse;
import com.bookworm.bookstore.common.dto.BookSummaryResponse;
import com.bookworm.bookstore.common.web.PageResponse;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;

@RestController
@RequestMapping("/api/v1/books")
@Validated
public class BookController {

    private final BookSearchService searchService;
    private final BookQueryService queryService;
    private final RelatedBooksService relatedBooksService;

    public BookController(BookSearchService searchService, BookQueryService queryService,
                          RelatedBooksService relatedBooksService) {
        this.searchService = searchService;
        this.queryService = queryService;
        this.relatedBooksService = relatedBooksService;
    }

    @GetMapping
    public PageResponse<BookSummaryResponse> search(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) Long authorId,
            @RequestParam(required = false) Long publisherId,
            @RequestParam(required = false) String language,
            @RequestParam(required = false) List<BookFormat> format,
            @RequestParam(required = false) BigDecimal minPrice,
            @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(required = false) BigDecimal minRating,
            @RequestParam(required = false) Boolean inStock,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        return searchService.search(q, category, authorId, publisherId, language, format, minPrice, maxPrice,
                minRating, inStock, sort, page, size);
    }

    @GetMapping("/{bookId}")
    public BookDetailResponse get(@PathVariable Long bookId) {
        return queryService.detail(bookId);
    }

    @GetMapping("/{bookId}/related")
    public RelatedBooksResponse related(@PathVariable Long bookId,
                                        @RequestParam(defaultValue = "4") @Min(1) @Max(20) int limit) {
        return relatedBooksService.related(bookId, limit);
    }
}
