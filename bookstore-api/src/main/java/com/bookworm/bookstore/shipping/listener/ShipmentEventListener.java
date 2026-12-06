package com.bookworm.bookstore.shipping.listener;

import com.bookworm.bookstore.common.events.OrderAddressChangedEvent;
import com.bookworm.bookstore.common.events.OrderStatusChangedEvent;
import com.bookworm.bookstore.shipping.service.ShipmentService;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Creates / syncs shipments when the order status changes (synchronous, same transaction). */
@Component
public class ShipmentEventListener {

    private final ShipmentService shipmentService;

    public ShipmentEventListener(ShipmentService shipmentService) {
        this.shipmentService = shipmentService;
    }

    @EventListener
    public void onOrderStatusChanged(OrderStatusChangedEvent event) {
        shipmentService.onOrderStatusChanged(event);
    }

    @EventListener
    public void onOrderAddressChanged(OrderAddressChangedEvent event) {
        shipmentService.onOrderAddressChanged(event);
    }
}
