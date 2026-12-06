package com.bookworm.bookstore.catalog.repository;

import com.bookworm.bookstore.catalog.domain.Publisher;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PublisherRepository extends JpaRepository<Publisher, Long> {

    Optional<Publisher> findBySlug(String slug);

    boolean existsBySlug(String slug);

    Page<Publisher> findByNameContainingIgnoreCase(String name, Pageable pageable);
}
