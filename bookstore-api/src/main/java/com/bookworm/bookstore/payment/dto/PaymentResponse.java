package com.bookworm.bookstore.payment.dto;

import com.bookworm.bookstore.common.util.MoneyUtil;
import com.bookworm.bookstore.payment.domain.Payment;
import com.bookworm.bookstore.payment.domain.PaymentMethod;
import com.bookworm.bookstore.payment.domain.PaymentStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record PaymentResponse(Long id, Long orderId, String orderNumber, PaymentMethod method, PaymentStatus status,
                              BigDecimal amount, String currency, String transactionRef, String cardNetwork,
                              String maskedCard, String upiIdMasked, String failureReason, Instant initiatedAt,
                              Instant completedAt, List<RefundResponse> refunds) {

    /** Must be called inside a transaction (reads the lazy order). */
    public static PaymentResponse from(Payment p, List<RefundResponse> refunds) {
        return new PaymentResponse(p.getId(), p.getOrder().getId(), p.getOrder().getOrderNumber(), p.getMethod(),
                p.getStatus(), MoneyUtil.scale(p.getAmount()), p.getCurrency(), p.getTransactionRef(),
                p.getCardNetwork(), p.getMaskedCard(), p.getUpiIdMasked(), p.getFailureReason(), p.getInitiatedAt(),
                p.getCompletedAt(), refunds == null ? List.of() : refunds);
    }
}
