package com.bookworm.bookstore.user.repository;

import com.bookworm.bookstore.user.domain.Address;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AddressRepository extends JpaRepository<Address, Long> {

    List<Address> findByUserIdOrderByIsDefaultDescCreatedAtDesc(Long userId);

    Optional<Address> findByIdAndUserId(Long id, Long userId);

    long countByUserId(Long userId);

    Optional<Address> findFirstByUserIdOrderByCreatedAtDesc(Long userId);

    List<Address> findByUserIdAndIsDefaultTrue(Long userId);
}
