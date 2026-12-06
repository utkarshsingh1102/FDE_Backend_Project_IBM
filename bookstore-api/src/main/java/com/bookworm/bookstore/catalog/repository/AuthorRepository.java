package com.bookworm.bookstore.catalog.repository;

import com.bookworm.bookstore.catalog.domain.Author;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AuthorRepository extends JpaRepository<Author, Long> {

    Optional<Author> findBySlug(String slug);

    boolean existsBySlug(String slug);

    Page<Author> findByNameContainingIgnoreCase(String name, Pageable pageable);
}
