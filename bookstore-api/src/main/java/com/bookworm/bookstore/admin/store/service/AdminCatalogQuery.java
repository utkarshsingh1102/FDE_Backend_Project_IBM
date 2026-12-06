package com.bookworm.bookstore.admin.store.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Tuple;
import org.springframework.stereotype.Repository;

import java.util.HashMap;
import java.util.Map;

/** Counting queries for the admin store/catalog views (all books, active or not). */
@Repository
public class AdminCatalogQuery {

    private final EntityManager em;

    public AdminCatalogQuery(EntityManager em) {
        this.em = em;
    }

    public long countBooks(Long catalogId) {
        return em.createQuery("select count(b) from Book b where b.catalog.id = :id", Long.class)
                .setParameter("id", catalogId).getSingleResult();
    }

    /** storeId → number of catalogs. */
    public Map<Long, Long> catalogCountsByStore() {
        Map<Long, Long> result = new HashMap<>();
        for (Tuple t : em.createQuery("select c.store.id, count(c) from Catalog c group by c.store.id", Tuple.class)
                .getResultList()) {
            result.put(t.get(0, Long.class), t.get(1, Long.class));
        }
        return result;
    }

    /** catalogId → number of books for the catalogs of one store. */
    public Map<Long, Long> bookCountsByCatalog(Long storeId) {
        Map<Long, Long> result = new HashMap<>();
        for (Tuple t : em.createQuery("select b.catalog.id, count(b) from Book b where b.catalog.store.id = :sid "
                + "group by b.catalog.id", Tuple.class).setParameter("sid", storeId).getResultList()) {
            result.put(t.get(0, Long.class), t.get(1, Long.class));
        }
        return result;
    }
}
