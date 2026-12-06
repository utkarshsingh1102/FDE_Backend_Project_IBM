package com.bookworm.bookstore.order.dto;

import com.bookworm.bookstore.common.dto.PriceSummaryResponse;
import com.bookworm.bookstore.order.domain.OrderStatus;
import com.bookworm.bookstore.payment.domain.PaymentStatus;
import com.bookworm.bookstore.shipping.domain.ShippingZone;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** openapi {@code Order}. {@code statusHistory} is newest first. */
public record OrderResponse(Long id, String orderNumber, Long userId, OrderStatus status, List<OrderItemResponse> items,
                            PriceSummaryResponse priceSummary, int pointsEarned,
                            ShippingAddressResponse shippingAddress, ShippingZone shippingZone,
                            LocalDate estimatedDeliveryDate, Instant placedAt, Instant confirmedAt, Instant shippedAt,
                            Instant deliveredAt, Instant cancelledAt, String cancellationReason,
                            Instant returnRequestedAt, String returnReason, Instant returnedAt, boolean canCancel,
                            Instant cancelDeadline, boolean canReturn, Instant returnDeadline,
                            PaymentStatus paymentStatus, List<OrderStatusChangeResponse> statusHistory) {
}
