package com.bookworm.bookstore.store.repository;

import com.bookworm.bookstore.store.domain.Catalog;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface CatalogRepository extends JpaRepository<Catalog, Long> {

    List<Catalog> findByStoreIdOrderByIdAsc(Long storeId);

    boolean existsBySlug(String slug);
}
