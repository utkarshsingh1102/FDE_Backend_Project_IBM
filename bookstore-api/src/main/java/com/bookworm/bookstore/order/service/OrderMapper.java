package com.bookworm.bookstore.order.service;

import com.bookworm.bookstore.common.dto.PriceSummaryResponse;
import com.bookworm.bookstore.common.pricing.PolicyProvider;
import com.bookworm.bookstore.common.pricing.PriceBreakdown;
import com.bookworm.bookstore.common.pricing.PricingCalculator;
import com.bookworm.bookstore.common.pricing.StorePolicySnapshot;
import com.bookworm.bookstore.common.util.MoneyUtil;
import com.bookworm.bookstore.order.domain.Order;
import com.bookworm.bookstore.order.domain.OrderStatus;
import com.bookworm.bookstore.order.dto.OrderItemResponse;
import com.bookworm.bookstore.order.dto.OrderResponse;
import com.bookworm.bookstore.order.dto.OrderStatusChangeResponse;
import com.bookworm.bookstore.order.dto.OrderSummaryResponse;
import com.bookworm.bookstore.order.dto.ShippingAddressResponse;
import com.bookworm.bookstore.payment.domain.Payment;
import com.bookworm.bookstore.payment.domain.PaymentStatus;
import com.bookworm.bookstore.payment.repository.PaymentRepository;
import com.bookworm.bookstore.shipping.domain.ShippingZone;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Order → DTOs, incl. the cancel/return eligibility computed from the clock and the default store policy. */
@Component
public class OrderMapper {

    private final PolicyProvider policyProvider;
    private final PricingCalculator pricingCalculator;
    private final PaymentRepository paymentRepository;
    private final Clock clock;

    public OrderMapper(PolicyProvider policyProvider, PricingCalculator pricingCalculator,
                       PaymentRepository paymentRepository, Clock clock) {
        this.policyProvider = policyProvider;
        this.pricingCalculator = pricingCalculator;
        this.paymentRepository = paymentRepository;
        this.clock = clock;
    }

    public OrderResponse toResponse(Order o) {
        StorePolicySnapshot policy = policyProvider.current();
        Instant now = Instant.now(clock);
        List<OrderStatusChangeResponse> history = new ArrayList<>(
                o.getStatusHistory().stream().map(OrderStatusChangeResponse::from).toList());
        Collections.reverse(history);
        PaymentStatus paymentStatus = paymentRepository.findByOrderIdOrderByInitiatedAtDescIdDesc(o.getId()).stream()
                .findFirst().map(Payment::getStatus).orElse(null);
        return new OrderResponse(o.getId(), o.getOrderNumber(), o.getUser().getId(), o.getStatus(), items(o),
                priceSummary(o, policy), o.getPointsEarned(), ShippingAddressResponse.from(o.getShippingAddress()),
                o.getShippingZone(), o.getEstimatedDeliveryDate(), o.getPlacedAt(), o.getConfirmedAt(),
                o.getShippedAt(), o.getDeliveredAt(), o.getCancelledAt(), o.getCancellationReason(),
                o.getReturnRequestedAt(), o.getReturnReason(), o.getReturnedAt(), canCancel(o, policy, now),
                cancelDeadline(o, policy), canReturn(o, policy, now), returnDeadline(o, policy), paymentStatus,
                history);
    }

    public OrderSummaryResponse toSummary(Order o) {
        StorePolicySnapshot policy = policyProvider.current();
        Instant now = Instant.now(clock);
        return new OrderSummaryResponse(o.getId(), o.getOrderNumber(), o.getUser().getId(), o.getStatus(),
                o.getPlacedAt(), o.getItemCount(), o.getTotalAmount(), o.getEstimatedDeliveryDate(), items(o),
                canCancel(o, policy, now), canReturn(o, policy, now));
    }

    public List<OrderItemResponse> items(Order o) {
        return o.getItems().stream().map(OrderItemResponse::from).toList();
    }

    /** The order's stored snapshot as a {@link PriceSummaryResponse}. */
    PriceSummaryResponse priceSummary(Order o, StorePolicySnapshot policy) {
        boolean digital = o.getShippingZone() == ShippingZone.DIGITAL;
        boolean freeDelivery = !digital && o.getSubtotal().compareTo(policy.freeDeliveryThreshold()) >= 0;
        BigDecimal toFree = digital || freeDelivery ? MoneyUtil.ZERO
                : MoneyUtil.scale(policy.freeDeliveryThreshold().subtract(o.getSubtotal()));
        int pointsToEarn = o.getStatus().isPaid() ? o.getPointsEarned()
                : pricingCalculator.pointsToEarn(o.getTotalAmount(), policy);
        PriceBreakdown b = new PriceBreakdown(o.getItemCount(), o.getSubtotal(), o.getCouponCode(),
                o.getCouponDiscount(), o.getPointsRedeemed(), o.getPointsDiscount(), o.getTaxableAmount(),
                o.getTaxRatePercent(), o.getTaxAmount(), o.getDeliveryCharge(), freeDelivery, toFree,
                o.getTotalAmount(), pointsToEarn, 0);
        return PriceSummaryResponse.from(b);
    }

    // ------------------------------------------------------------------ BR-ORD-2 / BR-ORD-3 windows

    public static Instant cancelDeadline(Order o, StorePolicySnapshot policy) {
        return o.getPlacedAt().plus(Duration.ofHours(policy.cancellationWindowHours()));
    }

    public static Instant returnDeadline(Order o, StorePolicySnapshot policy) {
        return o.getDeliveredAt() == null ? null : o.getDeliveredAt().plus(Duration.ofDays(policy.returnWindowDays()));
    }

    public static boolean canCancel(Order o, StorePolicySnapshot policy, Instant now) {
        return (o.getStatus() == OrderStatus.PENDING_PAYMENT || o.getStatus() == OrderStatus.CONFIRMED)
                && !now.isAfter(cancelDeadline(o, policy));
    }

    public static boolean canReturn(Order o, StorePolicySnapshot policy, Instant now) {
        Instant deadline = returnDeadline(o, policy);
        return o.getStatus() == OrderStatus.DELIVERED && deadline != null && !now.isAfter(deadline);
    }
}
