package com.bookworm.bookstore.shipping.web;

import com.bookworm.bookstore.security.CurrentUser;
import com.bookworm.bookstore.shipping.dto.ShipmentResponse;
import com.bookworm.bookstore.shipping.service.ShipmentService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
public class ShipmentController {

    private final ShipmentService shipmentService;
    private final CurrentUser currentUser;

    public ShipmentController(ShipmentService shipmentService, CurrentUser currentUser) {
        this.shipmentService = shipmentService;
        this.currentUser = currentUser;
    }

    @GetMapping("/orders/{orderId}/shipments")
    public List<ShipmentResponse> listForOrder(@PathVariable Long orderId) {
        return shipmentService.listForOrder(orderId, currentUser.requireUserId(), currentUser.isAdmin());
    }

    @GetMapping("/shipments/track/{trackingNumber}")
    public ShipmentResponse track(@PathVariable String trackingNumber) {
        return shipmentService.track(trackingNumber, currentUser.requireUserId(), currentUser.isAdmin());
    }
}
