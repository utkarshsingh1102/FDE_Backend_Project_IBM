package com.bookworm.bookstore.order.web;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;
import com.bookworm.bookstore.order.dto.CheckoutPreviewResponse;
import com.bookworm.bookstore.order.dto.CheckoutRequest;
import com.bookworm.bookstore.order.dto.OrderResponse;
import com.bookworm.bookstore.order.service.CheckoutService;
import com.bookworm.bookstore.security.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;

/** FR-50 checkout preview, FR-51 place order. */
@RestController
public class CheckoutController {

    private final CheckoutService checkoutService;
    private final CurrentUser currentUser;

    public CheckoutController(CheckoutService checkoutService, CurrentUser currentUser) {
        this.checkoutService = checkoutService;
        this.currentUser = currentUser;
    }

    @PostMapping("/api/v1/checkout/preview")
    public CheckoutPreviewResponse preview(@Valid @RequestBody CheckoutRequest request) {
        return checkoutService.preview(currentUser.requireUserId(), request);
    }

    @PostMapping("/api/v1/orders")
    @ResponseStatus(HttpStatus.CREATED)
    public ResponseEntity<OrderResponse> placeOrder(@Valid @RequestBody CheckoutRequest request) {
        OrderResponse order = checkoutService.placeOrder(currentUser.requireUserId(), request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(order.id()).toUri();
        return ResponseEntity.created(location).body(order);
    }
}
