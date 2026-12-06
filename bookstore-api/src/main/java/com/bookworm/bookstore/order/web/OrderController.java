package com.bookworm.bookstore.order.web;

import com.bookworm.bookstore.common.web.PageResponse;
import com.bookworm.bookstore.order.domain.OrderStatus;
import com.bookworm.bookstore.order.dto.CancelOrderRequest;
import com.bookworm.bookstore.order.dto.ChangeOrderAddressRequest;
import com.bookworm.bookstore.order.dto.OrderResponse;
import com.bookworm.bookstore.order.dto.OrderSummaryResponse;
import com.bookworm.bookstore.order.dto.PurchaseConfirmationResponse;
import com.bookworm.bookstore.order.dto.ReturnOrderRequest;
import com.bookworm.bookstore.order.service.OrderCommandService;
import com.bookworm.bookstore.order.service.OrderQueryService;
import com.bookworm.bookstore.security.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The caller's orders: history, detail, modify address, cancel, return, confirmation (FR-52..57). */
@RestController
@RequestMapping("/api/v1/orders")
public class OrderController {

    private final OrderQueryService orderQueryService;
    private final OrderCommandService orderCommandService;
    private final CurrentUser currentUser;

    public OrderController(OrderQueryService orderQueryService, OrderCommandService orderCommandService,
                           CurrentUser currentUser) {
        this.orderQueryService = orderQueryService;
        this.orderCommandService = orderCommandService;
        this.currentUser = currentUser;
    }

    @GetMapping
    public PageResponse<OrderSummaryResponse> list(@RequestParam(required = false) OrderStatus status,
                                                   @RequestParam(required = false) Integer page,
                                                   @RequestParam(required = false) Integer size) {
        return orderQueryService.listMine(currentUser.requireUserId(), status, page, size);
    }

    @GetMapping("/{orderId}")
    public OrderResponse get(@PathVariable Long orderId) {
        return orderQueryService.getMine(currentUser.requireUserId(), orderId);
    }

    @PatchMapping("/{orderId}/address")
    public OrderResponse changeAddress(@PathVariable Long orderId,
                                       @Valid @RequestBody ChangeOrderAddressRequest request) {
        return orderCommandService.changeAddress(currentUser.requireUserId(), orderId, request.addressId());
    }

    @PostMapping("/{orderId}/cancel")
    public OrderResponse cancel(@PathVariable Long orderId,
                                @Valid @RequestBody(required = false) CancelOrderRequest request) {
        return orderCommandService.cancel(currentUser.requireUserId(), orderId,
                request == null ? null : request.reason());
    }

    @PostMapping("/{orderId}/return")
    public OrderResponse requestReturn(@PathVariable Long orderId, @Valid @RequestBody ReturnOrderRequest request) {
        return orderCommandService.requestReturn(currentUser.requireUserId(), orderId, request.reason());
    }

    @GetMapping("/{orderId}/confirmation")
    public PurchaseConfirmationResponse confirmation(@PathVariable Long orderId) {
        return orderQueryService.confirmation(currentUser.requireUserId(), orderId);
    }
}
