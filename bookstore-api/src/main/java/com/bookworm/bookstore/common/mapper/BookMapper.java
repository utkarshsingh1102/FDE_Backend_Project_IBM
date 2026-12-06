package com.bookworm.bookstore.common.mapper;

import com.bookworm.bookstore.catalog.domain.Author;
import com.bookworm.bookstore.catalog.domain.Book;
import com.bookworm.bookstore.catalog.domain.Category;
import com.bookworm.bookstore.common.dto.AuthorRef;
import com.bookworm.bookstore.common.dto.BookDetailResponse;
import com.bookworm.bookstore.common.dto.BookSummaryResponse;
import com.bookworm.bookstore.common.dto.CategoryRef;
import com.bookworm.bookstore.common.dto.PublisherRef;
import com.bookworm.bookstore.common.pricing.DeliveryEstimator;
import com.bookworm.bookstore.store.domain.CatalogVisibility;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Book → card/detail DTOs. Touches lazy associations (author, publisher, categories, primaryCategory.parent,
 * catalog), so call it inside a transaction.
 */
@Component
public class BookMapper {

    private static final Comparator<Category> TAG_ORDER =
            Comparator.comparingInt(Category::getSortOrder).thenComparing(Category::getName);

    private final DeliveryEstimator deliveryEstimator;

    public BookMapper(DeliveryEstimator deliveryEstimator) {
        this.deliveryEstimator = deliveryEstimator;
    }

    public BookSummaryResponse toSummary(Book book) {
        return new BookSummaryResponse(book.getId(), book.getTitle(), book.getSlug(), AuthorRef.from(book.getAuthor()),
                book.getShortDescription(), book.getFormat(), book.getLanguage(), book.getPrice(),
                book.getCoverFrontUrl(), tags(book), book.getRatingAverage(), book.getRatingCount(),
                book.getStockQuantity() > 0, deliveryEstimator.estimateForBook(book));
    }

    public BookDetailResponse toDetail(Book book) {
        Author author = book.getAuthor();
        Category primary = book.getPrimaryCategory();
        List<CategoryRef> breadcrumb = new ArrayList<>(2);
        if (primary != null) {
            if (primary.getParent() != null) {
                breadcrumb.add(CategoryRef.from(primary.getParent()));
            }
            breadcrumb.add(CategoryRef.from(primary));
        }
        LocalDate eta = deliveryEstimator.estimateForBook(book);
        return new BookDetailResponse(book.getId(), book.getTitle(), book.getSlug(), AuthorRef.from(author),
                book.getShortDescription(), book.getFormat(), book.getLanguage(), book.getPrice(),
                book.getCoverFrontUrl(), tags(book), book.getRatingAverage(), book.getRatingCount(),
                book.getStockQuantity() > 0, eta,
                book.getIsbn(), book.getDescription(), PublisherRef.from(book.getPublisher()), author.getBio(),
                author.getPhotoUrl(), primary == null ? null : CategoryRef.from(primary), breadcrumb,
                book.getPageCount(), book.getStockQuantity(), book.getCopiesSold(), book.getPublishedDate(),
                book.getCoverBackUrl(), book.getDeliveryDays(), book.getCatalog().getId(),
                book.getCatalog().getVisibility() == CatalogVisibility.MEMBERS_ONLY, book.isActive());
    }

    private static List<CategoryRef> tags(Book book) {
        return book.getCategories().stream().sorted(TAG_ORDER).map(CategoryRef::from).toList();
    }
}
