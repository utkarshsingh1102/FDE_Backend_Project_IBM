package com.bookworm.bookstore.order.web;

import com.bookworm.bookstore.common.web.PageResponse;
import com.bookworm.bookstore.order.domain.OrderStatus;
import com.bookworm.bookstore.order.dto.OrderResponse;
import com.bookworm.bookstore.order.dto.OrderStatusUpdateRequest;
import com.bookworm.bookstore.order.dto.OrderSummaryResponse;
import com.bookworm.bookstore.order.service.OrderCommandService;
import com.bookworm.bookstore.order.service.OrderQueryService;
import com.bookworm.bookstore.security.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** FR-58 admin order management (ADMIN only via the security matrix). */
@RestController
@RequestMapping("/api/v1/admin/orders")
public class AdminOrderController {

    private final OrderQueryService orderQueryService;
    private final OrderCommandService orderCommandService;
    private final CurrentUser currentUser;

    public AdminOrderController(OrderQueryService orderQueryService, OrderCommandService orderCommandService,
                                CurrentUser currentUser) {
        this.orderQueryService = orderQueryService;
        this.orderCommandService = orderCommandService;
        this.currentUser = currentUser;
    }

    @GetMapping
    public PageResponse<OrderSummaryResponse> list(@RequestParam(required = false) OrderStatus status,
                                                   @RequestParam(required = false) Long userId,
                                                   @RequestParam(required = false) Integer page,
                                                   @RequestParam(required = false) Integer size) {
        return orderQueryService.adminList(status, userId, page, size);
    }

    @GetMapping("/{orderId}")
    public OrderResponse get(@PathVariable Long orderId) {
        return orderQueryService.adminGet(orderId);
    }

    @PatchMapping("/{orderId}/status")
    public OrderResponse updateStatus(@PathVariable Long orderId, @Valid @RequestBody OrderStatusUpdateRequest request) {
        return orderCommandService.adminUpdateStatus(currentUser.requireUserId(), orderId, request.status(),
                request.note());
    }
}
