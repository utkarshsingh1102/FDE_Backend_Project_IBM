package com.bookworm.bookstore.common.events;

import com.bookworm.bookstore.shipping.domain.ShippingZone;

import java.time.LocalDate;

/**
 * Published by WP6 {@code OrderCommandService.changeAddress} after the delivery address of an order changed (FR-54).
 * Consumed synchronously by shipping so that an existing (not yet dispatched) forward shipment follows the new
 * destination pincode, zone and ETA.
 */
public record OrderAddressChangedEvent(Long orderId, Long userId, String pincode, ShippingZone zone,
                                       LocalDate estimatedDeliveryDate) {
}
