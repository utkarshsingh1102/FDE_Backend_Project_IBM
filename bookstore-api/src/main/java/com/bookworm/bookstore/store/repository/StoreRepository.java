package com.bookworm.bookstore.store.repository;

import com.bookworm.bookstore.store.domain.Store;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface StoreRepository extends JpaRepository<Store, Long> {

    Optional<Store> findByIsDefaultTrue();

    boolean existsByCode(String code);

    List<Store> findAllByOrderByIdAsc();
}
