package com.bookworm.bookstore.wallet.repository;

import com.bookworm.bookstore.wallet.domain.GiftPointTransaction;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import org.springframework.data.jpa.repository.JpaRepository;

public interface GiftPointTransactionRepository extends JpaRepository<GiftPointTransaction, Long> {

    Page<GiftPointTransaction> findByWalletIdOrderByCreatedAtDescIdDesc(Long walletId, Pageable pageable);
}
