package com.bookworm.bookstore.catalog.repository;

import com.bookworm.bookstore.catalog.domain.Book;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;

/**
 * Books. The counter methods below are the ONLY way to change {@code stock_quantity}, {@code copies_sold},
 * {@code rating_average} and {@code rating_count} (02-data-model §4). They are bulk JPQL updates: they do not
 * bump {@code @Version} and they clear the persistence context afterwards (reload entities you still need).
 */
public interface BookRepository extends JpaRepository<Book, Long>, JpaSpecificationExecutor<Book> {

    boolean existsByIsbn(String isbn);

    boolean existsBySlug(String slug);

    boolean existsByAuthorId(Long authorId);

    boolean existsByPublisherId(Long publisherId);

    boolean existsByCatalogId(Long catalogId);

    boolean existsByPrimaryCategoryId(Long categoryId);

    /** True when any book is tagged with the category (via {@code book_categories}). */
    @Query("select count(b) > 0 from Book b join b.categories c where c.id = :categoryId")
    boolean isCategoryUsed(@Param("categoryId") Long categoryId);

    /** Conditional decrement; returns 0 when stock is insufficient ({@code OUT_OF_STOCK}). */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Book b set b.stockQuantity = b.stockQuantity - :qty where b.id = :id and b.stockQuantity >= :qty")
    int decrementStock(@Param("id") Long id, @Param("qty") int qty);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Book b set b.stockQuantity = b.stockQuantity + :qty where b.id = :id")
    int incrementStock(@Param("id") Long id, @Param("qty") int qty);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Book b set b.copiesSold = b.copiesSold + :qty where b.id = :id")
    int incrementCopiesSold(@Param("id") Long id, @Param("qty") int qty);

    /** Decrements copies sold, never below zero. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Book b set b.copiesSold = case when b.copiesSold >= :qty then b.copiesSold - :qty else 0 end "
            + "where b.id = :id")
    int decrementCopiesSold(@Param("id") Long id, @Param("qty") int qty);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Book b set b.ratingAverage = :avg, b.ratingCount = :count where b.id = :id")
    int updateRating(@Param("id") Long id, @Param("avg") BigDecimal avg, @Param("count") int count);
}
