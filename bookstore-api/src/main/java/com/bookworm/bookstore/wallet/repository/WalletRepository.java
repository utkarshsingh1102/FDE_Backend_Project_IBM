package com.bookworm.bookstore.wallet.repository;

import com.bookworm.bookstore.wallet.domain.Wallet;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface WalletRepository extends JpaRepository<Wallet, Long> {

    Optional<Wallet> findByUserId(Long userId);
}
