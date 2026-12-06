package com.bookworm.bookstore.catalog.service;

import com.bookworm.bookstore.catalog.domain.Book;
import com.bookworm.bookstore.order.domain.OrderStatus;
import com.bookworm.bookstore.store.domain.CatalogVisibility;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Tuple;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** JPQL queries behind {@code GET /books/{id}/related} (FR-14). All results honour the entitlement rule. */
@Repository
public class BookRelationQuery {

    static final String VISIBLE = "b.active = true and b.catalog.active = true and b.catalog.visibility in :types";

    private final EntityManager em;

    public BookRelationQuery(EntityManager em) {
        this.em = em;
    }

    /** Same author or sharing one of {@code menuCategoryIds}; same-author first, then rating. */
    public List<Book> relatedReads(Long authorId, Collection<Long> menuCategoryIds, Collection<Long> excludeIds,
                                   Set<CatalogVisibility> types, int limit) {
        String sharing = menuCategoryIds.isEmpty() ? ""
                : " or b.id in (select t.id from Book t join t.categories c "
                + "where c.showInMenu = true and c.id in :catIds)";
        var query = em.createQuery("select b from Book b where " + VISIBLE + " and b.id not in :exclude "
                + "and (b.author.id = :authorId" + sharing + ") "
                + "order by case when b.author.id = :authorId then 0 else 1 end, "
                + "b.ratingAverage desc, b.ratingCount desc, b.id", Book.class)
                .setParameter("types", types)
                .setParameter("exclude", excludeIds)
                .setParameter("authorId", authorId);
        if (!menuCategoryIds.isEmpty()) {
            query.setParameter("catIds", menuCategoryIds);
        }
        return query.setMaxResults(limit).getResultList();
    }

    /** Same primary category, priced above the book and at most twice as much; best rated first. */
    public List<Book> upSell(Long primaryCategoryId, BigDecimal price, Collection<Long> excludeIds,
                             Set<CatalogVisibility> types, int limit) {
        return em.createQuery("select b from Book b where " + VISIBLE + " and b.id not in :exclude "
                + "and b.primaryCategory.id = :pid and b.price > :price and b.price <= :maxPrice "
                + "order by b.ratingAverage desc, b.ratingCount desc, b.id", Book.class)
                .setParameter("types", types)
                .setParameter("exclude", excludeIds)
                .setParameter("pid", primaryCategoryId)
                .setParameter("price", price)
                .setParameter("maxPrice", price.multiply(BigDecimal.valueOf(2)))
                .setMaxResults(limit)
                .getResultList();
    }

    /** Books co-occurring with {@code bookId} in paid orders, most frequent first. */
    public List<Book> boughtTogether(Long bookId, Collection<Long> excludeIds, Set<CatalogVisibility> types,
                                     int limit) {
        List<Tuple> rows = em.createQuery("select b.id, count(distinct o.id) from OrderItem mine "
                + "join mine.order o join o.items other join other.book b "
                + "where mine.book.id = :bookId and o.status in :paid and b.id not in :exclude and " + VISIBLE + " "
                + "group by b.id order by count(distinct o.id) desc, b.id", Tuple.class)
                .setParameter("bookId", bookId)
                .setParameter("paid", OrderStatus.paidStatuses())
                .setParameter("exclude", excludeIds)
                .setParameter("types", types)
                .setMaxResults(limit)
                .getResultList();
        return loadInOrder(rows.stream().map(t -> t.get(0, Long.class)).toList());
    }

    /** Fill for cross-sell: same parent category (or the category itself), different author, best selling first. */
    public List<Book> sameParentOtherAuthor(Long parentCategoryId, Long authorId, Collection<Long> excludeIds,
                                            Set<CatalogVisibility> types, int limit) {
        return em.createQuery("select b from Book b where " + VISIBLE + " and b.id not in :exclude "
                + "and b.author.id <> :authorId "
                + "and (b.primaryCategory.id = :pid or b.primaryCategory.parent.id = :pid) "
                + "order by b.copiesSold desc, b.id", Book.class)
                .setParameter("types", types)
                .setParameter("exclude", excludeIds)
                .setParameter("authorId", authorId)
                .setParameter("pid", parentCategoryId)
                .setMaxResults(limit)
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
