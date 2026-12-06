package com.bookworm.bookstore.catalog.service;

import com.bookworm.bookstore.catalog.domain.Author;
import com.bookworm.bookstore.catalog.dto.AuthorDetailResponse;
import com.bookworm.bookstore.catalog.dto.AuthorSummaryResponse;
import com.bookworm.bookstore.catalog.repository.AuthorRepository;
import com.bookworm.bookstore.common.access.BookAccessGuard;
import com.bookworm.bookstore.common.dto.BookSummaryResponse;
import com.bookworm.bookstore.common.exception.NotFoundException;
import com.bookworm.bookstore.common.web.PageRequests;
import com.bookworm.bookstore.common.web.PageResponse;
import com.bookworm.bookstore.security.CurrentUser;
import com.bookworm.bookstore.wishlist.repository.AuthorFollowRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

/** Writers: browse, detail ("About the writer") and their books (FR-18). */
@Service
public class AuthorService {

    private final AuthorRepository authorRepository;
    private final AuthorFollowRepository authorFollowRepository;
    private final BookSearchQuery searchQuery;
    private final BookQueryService bookQueryService;
    private final BookAccessGuard accessGuard;
    private final CurrentUser currentUser;

    public AuthorService(AuthorRepository authorRepository, AuthorFollowRepository authorFollowRepository,
                         BookSearchQuery searchQuery, BookQueryService bookQueryService, BookAccessGuard accessGuard,
                         CurrentUser currentUser) {
        this.authorRepository = authorRepository;
        this.authorFollowRepository = authorFollowRepository;
        this.searchQuery = searchQuery;
        this.bookQueryService = bookQueryService;
        this.accessGuard = accessGuard;
        this.currentUser = currentUser;
    }

    @Transactional(readOnly = true)
    public PageResponse<AuthorSummaryResponse> list(String q, Integer page, Integer size) {
        Pageable pageable = PageRequests.of(page, size, Sort.by("name").and(Sort.by("id")));
        Page<Author> authors = q == null || q.isBlank() ? authorRepository.findAll(pageable)
                : authorRepository.findByNameContainingIgnoreCase(q.trim(), pageable);
        List<Long> ids = authors.getContent().stream().map(Author::getId).toList();
        Map<Long, Long> counts = searchQuery.countVisibleByAuthor(ids, accessGuard.visibleCatalogTypes());
        return PageResponse.from(authors, a -> summary(a, counts.getOrDefault(a.getId(), 0L)));
    }

    @Transactional(readOnly = true)
    public AuthorDetailResponse get(Long authorId) {
        Author author = authorRepository.findById(authorId).orElseThrow(() -> NotFoundException.of("Author", authorId));
        return detail(author);
    }

    /** Detail view of an existing author (shared with the admin endpoints). */
    @Transactional(readOnly = true)
    public AuthorDetailResponse detail(Author author) {
        long bookCount = searchQuery.countVisibleByAuthor(List.of(author.getId()), accessGuard.visibleCatalogTypes())
                .getOrDefault(author.getId(), 0L);
        boolean followedByMe = currentUser.userId()
                .map(uid -> authorFollowRepository.existsByUserIdAndAuthorId(uid, author.getId()))
                .orElse(false);
        return new AuthorDetailResponse(author.getId(), author.getName(), author.getSlug(), author.getPhotoUrl(),
                bookCount, author.getBio(), authorFollowRepository.countByAuthorId(author.getId()), followedByMe);
    }

    @Transactional(readOnly = true)
    public PageResponse<BookSummaryResponse> books(Long authorId, Integer page, Integer size) {
        if (!authorRepository.existsById(authorId)) {
            throw NotFoundException.of("Author", authorId);
        }
        return bookQueryService.booksOf(BookFilter.ofAuthor(authorId), page, size);
    }

    private static AuthorSummaryResponse summary(Author a, long bookCount) {
        return new AuthorSummaryResponse(a.getId(), a.getName(), a.getSlug(), a.getPhotoUrl(), bookCount);
    }
}
