package com.bookworm.bookstore.admin.catalog.service;

import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Repository;

/** Uniqueness and counting queries for the admin catalog services (all books, active or not). */
@Repository
public class AdminMasterDataQuery {

    private final EntityManager em;

    public AdminMasterDataQuery(EntityManager em) {
        this.em = em;
    }

    /** True when another row (id != exceptId) of {@code entity} has {@code field} = value. Names are code constants. */
    public boolean valueTaken(String entity, String field, String value, Long exceptId) {
        Long count = em.createQuery("select count(e) from " + entity + " e where e." + field
                        + " = :value and e.id <> :exceptId", Long.class)
                .setParameter("value", value)
                .setParameter("exceptId", exceptId == null ? -1L : exceptId)
                .getSingleResult();
        return count > 0;
    }

    public long booksOfAuthor(Long authorId) {
        return em.createQuery("select count(b) from Book b where b.author.id = :id", Long.class)
                .setParameter("id", authorId).getSingleResult();
    }

    public long booksOfPublisher(Long publisherId) {
        return em.createQuery("select count(b) from Book b where b.publisher.id = :id", Long.class)
                .setParameter("id", publisherId).getSingleResult();
    }

    public long booksOfCategory(Long categoryId) {
        return em.createQuery("select count(distinct b.id) from Book b join b.categories c where c.id = :id",
                Long.class).setParameter("id", categoryId).getSingleResult();
    }
}
