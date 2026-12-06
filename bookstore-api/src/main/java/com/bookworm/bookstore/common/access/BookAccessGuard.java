package com.bookworm.bookstore.common.access;

import com.bookworm.bookstore.catalog.domain.Book;
import com.bookworm.bookstore.catalog.repository.BookRepository;
import com.bookworm.bookstore.common.exception.NotFoundException;
import com.bookworm.bookstore.security.CurrentUser;
import com.bookworm.bookstore.store.domain.Catalog;
import com.bookworm.bookstore.store.domain.CatalogVisibility;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumSet;
import java.util.Set;

/**
 * Catalog entitlement (FR-21, BR-ENT-1): guests see active books in active PUBLIC catalogs; any authenticated
 * user (CUSTOMER or ADMIN) additionally sees MEMBERS_ONLY catalogs. Inactive books/catalogs are only reachable
 * through the admin endpoints, which do not use this guard.
 */
@Component
public class BookAccessGuard {

    private final BookRepository bookRepository;
    private final CurrentUser currentUser;

    public BookAccessGuard(BookRepository bookRepository, CurrentUser currentUser) {
        this.bookRepository = bookRepository;
        this.currentUser = currentUser;
    }

    public boolean isVisible(Book book) {
        if (book == null || !book.isActive()) {
            return false;
        }
        Catalog catalog = book.getCatalog();
        if (catalog == null || !catalog.isActive()) {
            return false;
        }
        return visibleCatalogTypes().contains(catalog.getVisibility());
    }

    /** @throws NotFoundException "Book {id} not found" when missing or not visible to the caller */
    @Transactional(readOnly = true)
    public Book requireVisibleBook(Long bookId) {
        return bookRepository.findById(bookId)
                .filter(this::isVisible)
                .orElseThrow(() -> NotFoundException.of("Book", bookId));
    }

    /** {PUBLIC} for guests, {PUBLIC, MEMBERS_ONLY} for authenticated callers. */
    public Set<CatalogVisibility> visibleCatalogTypes() {
        return currentUser.isAuthenticated()
                ? EnumSet.of(CatalogVisibility.PUBLIC, CatalogVisibility.MEMBERS_ONLY)
                : EnumSet.of(CatalogVisibility.PUBLIC);
    }
}
