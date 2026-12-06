package com.bookworm.bookstore.wallet.dto;

import com.bookworm.bookstore.common.util.MoneyUtil;
import com.bookworm.bookstore.wallet.domain.WalletTransaction;
import com.bookworm.bookstore.wallet.domain.WalletTxnType;

import java.math.BigDecimal;
import java.time.Instant;

public record WalletTransactionResponse(Long id, WalletTxnType type, BigDecimal amount, BigDecimal balanceAfter,
                                        String reference, String description, Instant createdAt) {

    public static WalletTransactionResponse from(WalletTransaction t) {
        return new WalletTransactionResponse(t.getId(), t.getType(), MoneyUtil.scale(t.getAmount()),
                MoneyUtil.scale(t.getBalanceAfter()), t.getReference(), t.getDescription(), t.getCreatedAt());
    }
}
