package com.bookworm.bookstore.catalog.service;

import com.bookworm.bookstore.catalog.domain.Book;
import com.bookworm.bookstore.store.domain.CatalogVisibility;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Tuple;
import jakarta.persistence.criteria.AbstractQuery;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Order;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * JPA Criteria search over books (FR-11) plus the visible-book count aggregates used by category, author and
 * publisher listings. Every query applies the entitlement rule (active book, active catalog, visibility in the
 * caller's {@code types}); results are entities, so callers must map them inside a transaction.
 */
@Repository
public class BookSearchQuery {

    private static final char ESCAPE = '\\';

    private final EntityManager em;

    public BookSearchQuery(EntityManager em) {
        this.em = em;
    }

    public Page<Book> search(BookFilter filter, BookSort sort, Set<CatalogVisibility> types, Pageable pageable) {
        CriteriaBuilder cb = em.getCriteriaBuilder();

        CriteriaQuery<Long> countQuery = cb.createQuery(Long.class);
        Root<Book> countRoot = countQuery.from(Book.class);
        countQuery.select(cb.count(countRoot))
                .where(predicates(cb, countQuery, countRoot, filter, types).toArray(new Predicate[0]));
        long total = em.createQuery(countQuery).getSingleResult();

        CriteriaQuery<Book> query = cb.createQuery(Book.class);
        Root<Book> root = query.from(Book.class);
        query.select(root)
                .where(predicates(cb, query, root, filter, types).toArray(new Predicate[0]))
                .orderBy(orders(cb, root, filter, sort));
        List<Book> content = em.createQuery(query)
                .setFirstResult((int) pageable.getOffset())
                .setMaxResults(pageable.getPageSize())
                .getResultList();
        return new PageImpl<>(content, pageable, total);
    }

    private List<Predicate> predicates(CriteriaBuilder cb, AbstractQuery<?> query, Root<Book> root, BookFilter f,
                                       Set<CatalogVisibility> types) {
        List<Predicate> preds = new ArrayList<>();
        Join<?, ?> catalog = root.join("catalog");
        preds.add(cb.isTrue(root.get("active")));
        preds.add(cb.isTrue(catalog.get("active")));
        preds.add(catalog.get("visibility").in(types));

        if (f.q() != null && !f.q().isBlank()) {
            String pattern = "%" + escape(f.q().trim().toLowerCase(Locale.ROOT)) + "%";
            Join<?, ?> author = root.join("author");
            preds.add(cb.or(
                    cb.like(cb.lower(root.get("title")), pattern, ESCAPE),
                    cb.like(cb.lower(author.get("name")), pattern, ESCAPE),
                    cb.like(cb.lower(root.get("shortDescription")), pattern, ESCAPE)));
        }
        if (f.categoryIds() != null) {
            if (f.categoryIds().isEmpty()) {
                preds.add(cb.disjunction());
            } else {
                Subquery<Long> sub = query.subquery(Long.class);
                Root<Book> tagged = sub.from(Book.class);
                Join<?, ?> category = tagged.join("categories");
                sub.select(tagged.<Long>get("id")).where(category.get("id").in(f.categoryIds()));
                preds.add(root.get("id").in(sub));
            }
        }
        if (f.authorId() != null) {
            preds.add(cb.equal(root.get("author").get("id"), f.authorId()));
        }
        if (f.publisherId() != null) {
            preds.add(cb.equal(root.get("publisher").get("id"), f.publisherId()));
        }
        if (f.language() != null && !f.language().isBlank()) {
            preds.add(cb.equal(cb.lower(root.get("language")), f.language().trim().toLowerCase(Locale.ROOT)));
        }
        if (f.formats() != null && !f.formats().isEmpty()) {
            preds.add(root.get("format").in(f.formats()));
        }
        if (f.minPrice() != null) {
            preds.add(cb.greaterThanOrEqualTo(root.<java.math.BigDecimal>get("price"), f.minPrice()));
        }
        if (f.maxPrice() != null) {
            preds.add(cb.lessThanOrEqualTo(root.<java.math.BigDecimal>get("price"), f.maxPrice()));
        }
        if (f.minRating() != null) {
            preds.add(cb.greaterThanOrEqualTo(root.<java.math.BigDecimal>get("ratingAverage"), f.minRating()));
        }
        if (Boolean.TRUE.equals(f.inStock())) {
            preds.add(cb.greaterThan(root.<Integer>get("stockQuantity"), 0));
        }
        return preds;
    }

    private List<Order> orders(CriteriaBuilder cb, Root<Book> root, BookFilter f, BookSort sort) {
        List<Order> orders = new ArrayList<>();
        switch (sort) {
            case PRICE_ASC -> orders.add(cb.asc(root.get("price")));
            case PRICE_DESC -> orders.add(cb.desc(root.get("price")));
            case RATING -> {
                orders.add(cb.desc(root.get("ratingAverage")));
                orders.add(cb.desc(root.get("ratingCount")));
            }
            case NEWEST -> orders.add(cb.desc(cb.coalesce(root.<LocalDate>get("publishedDate"), LocalDate.of(1900, 1, 1))));
            case BESTSELLING -> orders.add(cb.desc(root.get("copiesSold")));
            case RELEVANCE -> {
                if (f.q() != null && !f.q().isBlank()) {
                    String q = f.q().trim().toLowerCase(Locale.ROOT);
                    Expression<String> title = cb.lower(root.get("title"));
                    Expression<Integer> rank = cb.<Integer>selectCase()
                            .when(cb.equal(title, q), 0)
                            .when(cb.like(title, escape(q) + "%", ESCAPE), 1)
                            .when(cb.like(title, "%" + escape(q) + "%", ESCAPE), 2)
                            .otherwise(3);
                    orders.add(cb.asc(rank));
                    orders.add(cb.desc(root.get("copiesSold")));
                } else {
                    orders.add(cb.desc(root.get("copiesSold")));
                    orders.add(cb.desc(root.get("ratingAverage")));
                }
            }
        }
        orders.add(cb.asc(root.get("id")));
        return orders;
    }

    private static String escape(String s) {
        return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    // ------------------------------------------------------------------ aggregates

    /** categoryId → number of visible books tagged with it (via book_categories). */
    public Map<Long, Long> countVisibleByCategory(Set<CatalogVisibility> types) {
        return counts("select c.id, count(distinct b.id) from Book b join b.categories c "
                + "where b.active = true and b.catalog.active = true and b.catalog.visibility in :types "
                + "group by c.id", types, null);
    }

    /** authorId → number of visible books (only ids present in {@code authorIds}). */
    public Map<Long, Long> countVisibleByAuthor(Collection<Long> authorIds, Set<CatalogVisibility> types) {
        if (authorIds.isEmpty()) {
            return Map.of();
        }
        return counts("select b.author.id, count(b) from Book b "
                + "where b.active = true and b.catalog.active = true and b.catalog.visibility in :types "
                + "and b.author.id in :ids group by b.author.id", types, authorIds);
    }

    /** publisherId → number of visible books (only ids present in {@code publisherIds}). */
    public Map<Long, Long> countVisibleByPublisher(Collection<Long> publisherIds, Set<CatalogVisibility> types) {
        if (publisherIds.isEmpty()) {
            return Map.of();
        }
        return counts("select b.publisher.id, count(b) from Book b "
                + "where b.active = true and b.catalog.active = true and b.catalog.visibility in :types "
                + "and b.publisher.id in :ids group by b.publisher.id", types, publisherIds);
    }

    private Map<Long, Long> counts(String jpql, Set<CatalogVisibility> types, Collection<Long> ids) {
        var query = em.createQuery(jpql, Tuple.class).setParameter("types", types);
        if (ids != null) {
            query.setParameter("ids", ids);
        }
        Map<Long, Long> result = new HashMap<>();
        for (Tuple t : query.getResultList()) {
            result.put(t.get(0, Long.class), t.get(1, Long.class));
        }
        return result;
    }
}
