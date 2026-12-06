package com.bookworm.bookstore.wallet.dto;

import com.bookworm.bookstore.wallet.domain.GiftPointTransaction;
import com.bookworm.bookstore.wallet.domain.PointTxnType;

import java.time.Instant;

public record PointTransactionResponse(Long id, PointTxnType type, int points, int balanceAfter, Long orderId,
                                       String description, Instant createdAt) {

    public static PointTransactionResponse from(GiftPointTransaction t) {
        return new PointTransactionResponse(t.getId(), t.getType(), t.getPoints(), t.getBalanceAfter(),
                t.getOrderId(), t.getDescription(), t.getCreatedAt());
    }
}
