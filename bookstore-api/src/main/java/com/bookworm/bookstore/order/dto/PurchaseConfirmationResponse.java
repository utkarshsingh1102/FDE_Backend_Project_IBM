package com.bookworm.bookstore.order.dto;

import com.bookworm.bookstore.payment.domain.PaymentMethod;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** openapi {@code PurchaseConfirmation}. */
public record PurchaseConfirmationResponse(Long orderId, String orderNumber, String message,
                                           List<OrderItemResponse> items, BigDecimal totalAmount,
                                           PaymentMethod paymentMethod, String transactionRef,
                                           LocalDate estimatedDeliveryDate, int pointsEarned) {

    public static final String MESSAGE = "Your purchase of the following reads is successful";
}
