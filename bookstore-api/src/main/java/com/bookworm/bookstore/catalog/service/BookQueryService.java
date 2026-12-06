package com.bookworm.bookstore.catalog.service;

import com.bookworm.bookstore.catalog.domain.Book;
import com.bookworm.bookstore.common.access.BookAccessGuard;
import com.bookworm.bookstore.common.dto.BookDetailResponse;
import com.bookworm.bookstore.common.dto.BookSummaryResponse;
import com.bookworm.bookstore.common.mapper.BookMapper;
import com.bookworm.bookstore.common.web.PageRequests;
import com.bookworm.bookstore.common.web.PageResponse;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Book detail and per-author / per-publisher book pages. */
@Service
public class BookQueryService {

    private final BookAccessGuard accessGuard;
    private final BookMapper bookMapper;
    private final BookSearchQuery searchQuery;

    public BookQueryService(BookAccessGuard accessGuard, BookMapper bookMapper, BookSearchQuery searchQuery) {
        this.accessGuard = accessGuard;
        this.bookMapper = bookMapper;
        this.searchQuery = searchQuery;
    }

    /** @throws com.bookworm.bookstore.common.exception.NotFoundException when missing or not visible */
    @Transactional(readOnly = true)
    public BookDetailResponse detail(Long bookId) {
        return bookMapper.toDetail(accessGuard.requireVisibleBook(bookId));
    }

    @Transactional(readOnly = true)
    public PageResponse<BookSummaryResponse> booksOf(BookFilter filter, Integer page, Integer size) {
        Page<Book> result = searchQuery.search(filter, BookSort.RELEVANCE, accessGuard.visibleCatalogTypes(),
                PageRequests.of(page, size));
        return PageResponse.from(result, bookMapper::toSummary);
    }
}
