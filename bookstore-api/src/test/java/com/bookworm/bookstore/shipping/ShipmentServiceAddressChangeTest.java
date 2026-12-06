package com.bookworm.bookstore.shipping;

import com.bookworm.bookstore.common.events.OrderAddressChangedEvent;
import com.bookworm.bookstore.common.pricing.DeliveryEstimator;
import com.bookworm.bookstore.order.domain.Order;
import com.bookworm.bookstore.order.repository.OrderRepository;
import com.bookworm.bookstore.shipping.domain.Shipment;
import com.bookworm.bookstore.shipping.domain.ShipmentStatus;
import com.bookworm.bookstore.shipping.domain.ShipmentType;
import com.bookworm.bookstore.shipping.domain.ShippingZone;
import com.bookworm.bookstore.shipping.repository.ShipmentRepository;
import com.bookworm.bookstore.shipping.service.ShipmentService;
import com.bookworm.bookstore.support.MutableClock;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Shipment follow-up of FR-54 (order address change → {@link OrderAddressChangedEvent}). */
class ShipmentServiceAddressChangeTest {

    ShipmentRepository shipments = mock(ShipmentRepository.class);
    MutableClock clock = new MutableClock();
    ShipmentService service = new ShipmentService(shipments, mock(OrderRepository.class),
            new DeliveryEstimator(clock), clock);

    private Shipment forward(ShipmentStatus status) {
        Shipment s = new Shipment();
        s.setOrder(mock(Order.class));
        s.setType(ShipmentType.FORWARD);
        s.setStatus(status);
        s.setZone(ShippingZone.LOCAL);
        s.setDestinationPincode("560034");
        s.setEstimatedDeliveryDate(LocalDate.parse("2026-12-10"));
        when(shipments.findFirstByOrderIdAndType(7L, ShipmentType.FORWARD)).thenReturn(Optional.of(s));
        return s;
    }

    private static OrderAddressChangedEvent toMumbai() {
        return new OrderAddressChangedEvent(7L, 3L, "400001", ShippingZone.NATIONAL, LocalDate.parse("2026-12-14"));
    }

    @Test
    void createdForwardShipmentFollowsTheNewAddress() {
        Shipment s = forward(ShipmentStatus.CREATED);

        service.onOrderAddressChanged(toMumbai());

        assertThat(s.getDestinationPincode()).isEqualTo("400001");
        assertThat(s.getZone()).isEqualTo(ShippingZone.NATIONAL);
        assertThat(s.getEstimatedDeliveryDate()).isEqualTo(LocalDate.parse("2026-12-14"));
        verify(shipments).save(s);
    }

    @Test
    void dispatchedShipmentIsLeftAlone() {
        Shipment s = forward(ShipmentStatus.IN_TRANSIT);

        service.onOrderAddressChanged(toMumbai());

        assertThat(s.getDestinationPincode()).isEqualTo("560034");
        assertThat(s.getZone()).isEqualTo(ShippingZone.LOCAL);
        verify(shipments, never()).save(any());
    }

    @Test
    void noShipmentYetIsANoOp() {
        when(shipments.findFirstByOrderIdAndType(7L, ShipmentType.FORWARD)).thenReturn(Optional.empty());

        service.onOrderAddressChanged(toMumbai());

        verify(shipments, never()).save(any());
    }
}
