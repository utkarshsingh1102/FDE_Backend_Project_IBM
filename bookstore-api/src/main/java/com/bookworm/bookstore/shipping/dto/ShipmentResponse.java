package com.bookworm.bookstore.shipping.dto;

import com.bookworm.bookstore.common.util.MoneyUtil;
import com.bookworm.bookstore.shipping.domain.Shipment;
import com.bookworm.bookstore.shipping.domain.ShipmentStatus;
import com.bookworm.bookstore.shipping.domain.ShipmentType;
import com.bookworm.bookstore.shipping.domain.ShippingZone;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record ShipmentResponse(Long id, Long orderId, String orderNumber, ShipmentType type, ShipmentStatus status,
                               String carrier, String trackingNumber, ShippingZone zone, BigDecimal shippingCharge,
                               String destinationPincode, LocalDate estimatedDeliveryDate, Instant shippedAt,
                               Instant deliveredAt, Instant cancelledAt, Instant createdAt) {

    /** Must be called inside a transaction (reads the lazy order). */
    public static ShipmentResponse from(Shipment s) {
        return new ShipmentResponse(s.getId(), s.getOrder().getId(), s.getOrder().getOrderNumber(), s.getType(),
                s.getStatus(), s.getCarrier(), s.getTrackingNumber(), s.getZone(),
                MoneyUtil.scale(s.getShippingCharge()), s.getDestinationPincode(), s.getEstimatedDeliveryDate(),
                s.getShippedAt(), s.getDeliveredAt(), s.getCancelledAt(), s.getCreatedAt());
    }
}
