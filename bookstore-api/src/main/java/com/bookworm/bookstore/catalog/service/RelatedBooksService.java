package com.bookworm.bookstore.catalog.service;

import com.bookworm.bookstore.catalog.domain.Book;
import com.bookworm.bookstore.catalog.domain.Category;
import com.bookworm.bookstore.catalog.dto.RelatedBooksResponse;
import com.bookworm.bookstore.common.access.BookAccessGuard;
import com.bookworm.bookstore.common.dto.BookSummaryResponse;
import com.bookworm.bookstore.common.mapper.BookMapper;
import com.bookworm.bookstore.store.domain.CatalogVisibility;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** Related reads, up-sell and cross-sell for the product page (FR-14). The three lists are disjoint. */
@Service
public class RelatedBooksService {

    private final BookAccessGuard accessGuard;
    private final BookRelationQuery relationQuery;
    private final BookMapper bookMapper;

    public RelatedBooksService(BookAccessGuard accessGuard, BookRelationQuery relationQuery, BookMapper bookMapper) {
        this.accessGuard = accessGuard;
        this.relationQuery = relationQuery;
        this.bookMapper = bookMapper;
    }

    @Transactional(readOnly = true)
    public RelatedBooksResponse related(Long bookId, int limit) {
        Book book = accessGuard.requireVisibleBook(bookId);
        Set<CatalogVisibility> types = accessGuard.visibleCatalogTypes();
        Set<Long> exclude = new HashSet<>();
        exclude.add(book.getId());

        Set<Long> menuCategoryIds = book.getCategories().stream()
                .filter(Category::isShowInMenu).map(Category::getId).collect(Collectors.toSet());
        List<Book> relatedReads = relationQuery.relatedReads(book.getAuthor().getId(), menuCategoryIds, exclude,
                types, limit);
        relatedReads.forEach(b -> exclude.add(b.getId()));

        List<Book> upSell = relationQuery.upSell(book.getPrimaryCategory().getId(), book.getPrice(), exclude, types,
                limit);
        upSell.forEach(b -> exclude.add(b.getId()));

        List<Book> crossSell = new ArrayList<>(relationQuery.boughtTogether(book.getId(), exclude, types, limit));
        crossSell.forEach(b -> exclude.add(b.getId()));
        if (crossSell.size() < limit) {
            Category primary = book.getPrimaryCategory();
            Long parentId = primary.getParent() != null ? primary.getParent().getId() : primary.getId();
            crossSell.addAll(relationQuery.sameParentOtherAuthor(parentId, book.getAuthor().getId(), exclude, types,
                    limit - crossSell.size()));
        }
        return new RelatedBooksResponse(summaries(relatedReads), summaries(upSell), summaries(crossSell));
    }

    private List<BookSummaryResponse> summaries(List<Book> books) {
        return books.stream().map(bookMapper::toSummary).toList();
    }
}
