package com.bookworm.bookstore.catalog.service;

import com.bookworm.bookstore.catalog.domain.Publisher;
import com.bookworm.bookstore.catalog.dto.PublisherResponse;
import com.bookworm.bookstore.catalog.repository.PublisherRepository;
import com.bookworm.bookstore.common.access.BookAccessGuard;
import com.bookworm.bookstore.common.dto.BookSummaryResponse;
import com.bookworm.bookstore.common.exception.NotFoundException;
import com.bookworm.bookstore.common.web.PageRequests;
import com.bookworm.bookstore.common.web.PageResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

/** Publishers: browse, detail and their books (FR-19). */
@Service
public class PublisherService {

    private final PublisherRepository publisherRepository;
    private final BookSearchQuery searchQuery;
    private final BookQueryService bookQueryService;
    private final BookAccessGuard accessGuard;

    public PublisherService(PublisherRepository publisherRepository, BookSearchQuery searchQuery,
                            BookQueryService bookQueryService, BookAccessGuard accessGuard) {
        this.publisherRepository = publisherRepository;
        this.searchQuery = searchQuery;
        this.bookQueryService = bookQueryService;
        this.accessGuard = accessGuard;
    }

    @Transactional(readOnly = true)
    public PageResponse<PublisherResponse> list(String q, Integer page, Integer size) {
        Pageable pageable = PageRequests.of(page, size, Sort.by("name").and(Sort.by("id")));
        Page<Publisher> publishers = q == null || q.isBlank() ? publisherRepository.findAll(pageable)
                : publisherRepository.findByNameContainingIgnoreCase(q.trim(), pageable);
        List<Long> ids = publishers.getContent().stream().map(Publisher::getId).toList();
        Map<Long, Long> counts = searchQuery.countVisibleByPublisher(ids, accessGuard.visibleCatalogTypes());
        return PageResponse.from(publishers, p -> toResponse(p, counts.getOrDefault(p.getId(), 0L)));
    }

    @Transactional(readOnly = true)
    public PublisherResponse get(Long publisherId) {
        Publisher publisher = publisherRepository.findById(publisherId)
                .orElseThrow(() -> NotFoundException.of("Publisher", publisherId));
        return detail(publisher);
    }

    /** Detail view of an existing publisher (shared with the admin endpoints). */
    @Transactional(readOnly = true)
    public PublisherResponse detail(Publisher publisher) {
        long count = searchQuery.countVisibleByPublisher(List.of(publisher.getId()), accessGuard.visibleCatalogTypes())
                .getOrDefault(publisher.getId(), 0L);
        return toResponse(publisher, count);
    }

    @Transactional(readOnly = true)
    public PageResponse<BookSummaryResponse> books(Long publisherId, Integer page, Integer size) {
        if (!publisherRepository.existsById(publisherId)) {
            throw NotFoundException.of("Publisher", publisherId);
        }
        return bookQueryService.booksOf(BookFilter.ofPublisher(publisherId), page, size);
    }

    private static PublisherResponse toResponse(Publisher p, long bookCount) {
        return new PublisherResponse(p.getId(), p.getName(), p.getSlug(), p.getDescription(), p.getWebsite(),
                p.getLogoUrl(), bookCount);
    }
}
