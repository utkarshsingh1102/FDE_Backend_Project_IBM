package com.bookworm.bookstore.store.repository;

import com.bookworm.bookstore.store.domain.StorePolicy;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface StorePolicyRepository extends JpaRepository<StorePolicy, Long> {

    Optional<StorePolicy> findByStoreId(Long storeId);
}
