package com.bookworm.bookstore.payment.dto;

import com.bookworm.bookstore.common.util.MoneyUtil;
import com.bookworm.bookstore.payment.domain.Refund;
import com.bookworm.bookstore.payment.domain.RefundDestination;
import com.bookworm.bookstore.payment.domain.RefundStatus;

import java.math.BigDecimal;
import java.time.Instant;

public record RefundResponse(Long id, BigDecimal amount, RefundDestination destination, RefundStatus status,
                             String refundRef, String reason, Instant createdAt) {

    public static RefundResponse from(Refund r) {
        return new RefundResponse(r.getId(), MoneyUtil.scale(r.getAmount()), r.getDestination(), r.getStatus(),
                r.getRefundRef(), r.getReason(), r.getCreatedAt());
    }
}
