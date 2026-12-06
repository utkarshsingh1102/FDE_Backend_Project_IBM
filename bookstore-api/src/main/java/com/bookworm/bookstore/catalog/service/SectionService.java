package com.bookworm.bookstore.catalog.service;

import com.bookworm.bookstore.catalog.domain.Author;
import com.bookworm.bookstore.catalog.domain.Book;
import com.bookworm.bookstore.catalog.domain.Category;
import com.bookworm.bookstore.catalog.repository.BookRepository;
import com.bookworm.bookstore.common.access.BookAccessGuard;
import com.bookworm.bookstore.common.dto.BookSummaryResponse;
import com.bookworm.bookstore.common.mapper.BookMapper;
import com.bookworm.bookstore.security.CurrentUser;
import com.bookworm.bookstore.store.domain.CatalogVisibility;
import com.bookworm.bookstore.wishlist.domain.AuthorFollow;
import com.bookworm.bookstore.wishlist.domain.WishlistItem;
import com.bookworm.bookstore.wishlist.repository.AuthorFollowRepository;
import com.bookworm.bookstore.wishlist.repository.WishlistItemRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Home-page sections: recommended, bestsellers this month and new launches (FR-15..17). */
@Service
public class SectionService {

    static final int NEW_LAUNCH_DAYS = 90;
    private static final long NONE = -1L;

    private final SectionQuery sectionQuery;
    private final BookAccessGuard accessGuard;
    private final BookMapper bookMapper;
    private final CurrentUser currentUser;
    private final AuthorFollowRepository authorFollowRepository;
    private final WishlistItemRepository wishlistItemRepository;
    private final BookRepository bookRepository;
    private final Clock clock;

    public SectionService(SectionQuery sectionQuery, BookAccessGuard accessGuard, BookMapper bookMapper,
                          CurrentUser currentUser, AuthorFollowRepository authorFollowRepository,
                          WishlistItemRepository wishlistItemRepository, BookRepository bookRepository, Clock clock) {
        this.sectionQuery = sectionQuery;
        this.accessGuard = accessGuard;
        this.bookMapper = bookMapper;
        this.currentUser = currentUser;
        this.authorFollowRepository = authorFollowRepository;
        this.wishlistItemRepository = wishlistItemRepository;
        this.bookRepository = bookRepository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<BookSummaryResponse> bestsellers(int limit) {
        Set<CatalogVisibility> types = accessGuard.visibleCatalogTypes();
        Instant monthStart = LocalDate.now(clock).withDayOfMonth(1).atStartOfDay(clock.getZone()).toInstant();
        List<Book> result = new ArrayList<>(sectionQuery.topSellersSince(monthStart, types, limit));
        if (result.size() < limit) {
            result.addAll(sectionQuery.topByCopiesSold(ids(result), types, limit - result.size()));
        }
        return summaries(result);
    }

    @Transactional(readOnly = true)
    public List<BookSummaryResponse> newLaunches(int limit) {
        Set<CatalogVisibility> types = accessGuard.visibleCatalogTypes();
        LocalDate today = LocalDate.now(clock);
        List<Book> result = new ArrayList<>(
                sectionQuery.publishedBetween(today.minusDays(NEW_LAUNCH_DAYS), today, types, limit));
        if (result.size() < limit) {
            result.addAll(sectionQuery.newest(ids(result), types, limit - result.size()));
        }
        return summaries(result);
    }

    @Transactional(readOnly = true)
    public List<BookSummaryResponse> recommended(int limit) {
        Set<CatalogVisibility> types = accessGuard.visibleCatalogTypes();
        Optional<Long> userId = currentUser.userId();
        List<Book> result = new ArrayList<>();
        Set<Long> purchased = new HashSet<>();
        if (userId.isPresent()) {
            purchased.addAll(sectionQuery.purchasedBookIds(userId.get()));
            result.addAll(personalised(userId.get(), purchased, types, limit));
        }
        if (result.size() < limit) {
            Set<Long> exclude = new HashSet<>(purchased);
            exclude.addAll(ids(result));
            result.addAll(sectionQuery.topRated(exclude.isEmpty() ? Set.of(NONE) : exclude, types,
                    limit - result.size()));
        }
        return summaries(result);
    }

    /**
     * Scoring (FR-15): +3 when the author is one the user bought, follows or wishlisted; +1 per shared menu category
     * with purchased/wishlisted books. Sorted by score, rating, copies sold, id; purchased books excluded.
     */
    private List<Book> personalised(Long userId, Set<Long> purchased, Set<CatalogVisibility> types, int limit) {
        Set<Long> authorIds = new LinkedHashSet<>();
        Set<Long> categoryIds = new LinkedHashSet<>();
        for (Book b : bookRepository.findAllById(purchased)) {
            collect(b, authorIds, categoryIds);
        }
        for (WishlistItem item : wishlistItemRepository.findByUserIdOrderByCreatedAtDesc(userId)) {
            collect(item.getBook(), authorIds, categoryIds);
        }
        for (AuthorFollow follow : authorFollowRepository.findByUserIdOrderByCreatedAtDesc(userId)) {
            authorIds.add(follow.getAuthor().getId());
        }
        if (authorIds.isEmpty() && categoryIds.isEmpty()) {
            return List.of();
        }
        List<Book> candidates = sectionQuery.candidates(
                authorIds.isEmpty() ? Set.of(NONE) : authorIds,
                categoryIds.isEmpty() ? Set.of(NONE) : categoryIds,
                purchased.isEmpty() ? Set.of(NONE) : purchased, types);
        return candidates.stream()
                .sorted(Comparator.comparingInt((Book b) -> -score(b, authorIds, categoryIds))
                        .thenComparing(Comparator.comparing(Book::getRatingAverage).reversed())
                        .thenComparing(Comparator.comparingInt(Book::getCopiesSold).reversed())
                        .thenComparing(Book::getId))
                .limit(limit)
                .toList();
    }

    static int score(Book book, Set<Long> authorIds, Set<Long> categoryIds) {
        int score = authorIds.contains(book.getAuthor().getId()) ? 3 : 0;
        for (Category c : book.getCategories()) {
            if (c.isShowInMenu() && categoryIds.contains(c.getId())) {
                score++;
            }
        }
        return score;
    }

    private static void collect(Book book, Set<Long> authorIds, Set<Long> categoryIds) {
        Author author = book.getAuthor();
        authorIds.add(author.getId());
        for (Category c : book.getCategories()) {
            if (c.isShowInMenu()) {
                categoryIds.add(c.getId());
            }
        }
    }

    private static List<Long> ids(List<Book> books) {
        List<Long> ids = books.stream().map(Book::getId).toList();
        return ids.isEmpty() ? List.of(NONE) : ids;
    }

    private List<BookSummaryResponse> summaries(List<Book> books) {
        return books.stream().map(bookMapper::toSummary).toList();
    }
}
