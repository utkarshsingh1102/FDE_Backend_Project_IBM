package com.bookworm.bookstore.wishlist.service;

import com.bookworm.bookstore.catalog.domain.Book;
import com.bookworm.bookstore.store.domain.CatalogVisibility;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Visible-book queries per author (WP4 own query class; WP0 repositories are frozen). */
@Repository
public class WriterBookQuery {

    @PersistenceContext
    private EntityManager em;

    /** Number of visible books per author id (authors without visible books are absent). */
    public Map<Long, Long> countVisibleByAuthor(Collection<Long> authorIds, Collection<CatalogVisibility> visibility) {
        Map<Long, Long> result = new HashMap<>();
        if (authorIds.isEmpty()) {
            return result;
        }
        List<Object[]> rows = em.createQuery(
                        "select b.author.id, count(b) from Book b where b.author.id in :ids and b.active = true "
                                + "and b.catalog.active = true and b.catalog.visibility in :vis group by b.author.id",
                        Object[].class)
                .setParameter("ids", authorIds).setParameter("vis", visibility).getResultList();
        for (Object[] row : rows) {
            result.put((Long) row[0], (Long) row[1]);
        }
        return result;
    }

    /** Visible books of the given authors, publishedDate desc. */
    public Page<Book> findVisibleByAuthors(Collection<Long> authorIds, Collection<CatalogVisibility> visibility,
                                           Pageable pageable) {
        if (authorIds.isEmpty()) {
            return Page.empty(pageable);
        }
        String where = " where b.author.id in :ids and b.active = true and b.catalog.active = true "
                + "and b.catalog.visibility in :vis";
        Long total = em.createQuery("select count(b) from Book b" + where, Long.class)
                .setParameter("ids", authorIds).setParameter("vis", visibility).getSingleResult();
        List<Book> content = em.createQuery("select b from Book b" + where
                                + " order by b.publishedDate desc, b.id desc", Book.class)
                .setParameter("ids", authorIds).setParameter("vis", visibility)
                .setFirstResult((int) pageable.getOffset()).setMaxResults(pageable.getPageSize())
                .getResultList();
        return new PageImpl<>(content, pageable, total);
    }
}
