package com.bookworm.bookstore.catalog.service;

import com.bookworm.bookstore.catalog.domain.Book;
import com.bookworm.bookstore.order.domain.OrderStatus;
import com.bookworm.bookstore.store.domain.CatalogVisibility;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Tuple;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** JPQL queries behind the home-page sections (FR-15..17). All results honour the entitlement rule. */
@Repository
public class SectionQuery {

    private static final String VISIBLE = BookRelationQuery.VISIBLE;

    private final EntityManager em;

    public SectionQuery(EntityManager em) {
        this.em = em;
    }

    /** Books ranked by quantity sold in paid orders confirmed at/after {@code since}. */
    public List<Book> topSellersSince(Instant since, Set<CatalogVisibility> types, int limit) {
        List<Tuple> rows = em.createQuery("select b.id, sum(oi.quantity) from OrderItem oi join oi.book b "
                + "join oi.order o where o.status in :paid and o.confirmedAt >= :since and " + VISIBLE + " "
                + "group by b.id order by sum(oi.quantity) desc, b.id", Tuple.class)
                .setParameter("paid", OrderStatus.paidStatuses())
                .setParameter("since", since)
                .setParameter("types", types)
                .setMaxResults(limit)
                .getResultList();
        return loadInOrder(rows.stream().map(t -> t.get(0, Long.class)).toList());
    }

    /** All-time best selling books ({@code copiesSold desc}). */
    public List<Book> topByCopiesSold(Collection<Long> excludeIds, Set<CatalogVisibility> types, int limit) {
        return em.createQuery("select b from Book b where " + VISIBLE + " and b.id not in :exclude "
                + "order by b.copiesSold desc, b.ratingAverage desc, b.id", Book.class)
                .setParameter("types", types)
                .setParameter("exclude", excludeIds)
                .setMaxResults(limit)
                .getResultList();
    }

    /** Books published in {@code [from, to]}, newest first. */
    public List<Book> publishedBetween(LocalDate from, LocalDate to, Set<CatalogVisibility> types, int limit) {
        return em.createQuery("select b from Book b where " + VISIBLE + " and b.publishedDate >= :from "
                + "and b.publishedDate <= :to order by b.publishedDate desc, b.id", Book.class)
                .setParameter("types", types)
                .setParameter("from", from)
                .setParameter("to", to)
                .setMaxResults(limit)
                .getResultList();
    }

    /** Newest books overall (fill for new launches). */
    public List<Book> newest(Collection<Long> excludeIds, Set<CatalogVisibility> types, int limit) {
        return em.createQuery("select b from Book b where " + VISIBLE + " and b.id not in :exclude "
                + "order by coalesce(b.publishedDate, :epoch) desc, b.id", Book.class)
                .setParameter("types", types)
                .setParameter("exclude", excludeIds)
                .setParameter("epoch", LocalDate.of(1900, 1, 1))
                .setMaxResults(limit)
                .getResultList();
    }

    /** Top rated books (guest recommendations and fill). */
    public List<Book> topRated(Collection<Long> excludeIds, Set<CatalogVisibility> types, int limit) {
        return em.createQuery("select b from Book b where " + VISIBLE + " and b.id not in :exclude "
                + "order by b.ratingAverage desc, b.copiesSold desc, b.id", Book.class)
                .setParameter("types", types)
                .setParameter("exclude", excludeIds)
                .setMaxResults(limit)
                .getResultList();
    }

    /** Ids of books the user bought (an order in a paid status). */
    public List<Long> purchasedBookIds(Long userId) {
        return em.createQuery("select distinct oi.book.id from OrderItem oi "
                + "where oi.order.user.id = :userId and oi.order.status in :paid", Long.class)
                .setParameter("userId", userId)
                .setParameter("paid", OrderStatus.paidStatuses())
                .getResultList();
    }

    /** Visible books not excluded that are by one of {@code authorIds} or tagged with one of {@code categoryIds}. */
    public List<Book> candidates(Collection<Long> authorIds, Collection<Long> categoryIds,
                                 Collection<Long> excludeIds, Set<CatalogVisibility> types) {
        return em.createQuery("select b from Book b where " + VISIBLE + " and b.id not in :exclude "
                + "and (b.author.id in :authorIds or b.id in (select t.id from Book t join t.categories c "
                + "where c.showInMenu = true and c.id in :catIds))", Book.class)
                .setParameter("types", types)
                .setParameter("exclude", excludeIds)
                .setParameter("authorIds", authorIds)
                .setParameter("catIds", categoryIds)
                .getResultList();
    }

    private List<Book> loadInOrder(List<Long> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        Map<Long, Book> byId = new LinkedHashMap<>();
        em.createQuery("select b from Book b where b.id in :ids", Book.class)
                .setParameter("ids", ids)
                .getResultList()
                .forEach(b -> byId.put(b.getId(), b));
        return ids.stream().map(byId::get).toList();
    }
}
