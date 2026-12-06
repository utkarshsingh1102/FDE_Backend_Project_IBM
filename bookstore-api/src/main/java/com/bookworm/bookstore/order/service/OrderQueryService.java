package com.bookworm.bookstore.order.service;

import com.bookworm.bookstore.common.exception.BusinessRuleException;
import com.bookworm.bookstore.common.exception.ErrorCode;
import com.bookworm.bookstore.common.exception.NotFoundException;
import com.bookworm.bookstore.common.web.PageRequests;
import com.bookworm.bookstore.common.web.PageResponse;
import com.bookworm.bookstore.order.domain.Order;
import com.bookworm.bookstore.order.domain.OrderStatus;
import com.bookworm.bookstore.order.dto.OrderResponse;
import com.bookworm.bookstore.order.dto.OrderSummaryResponse;
import com.bookworm.bookstore.order.dto.PurchaseConfirmationResponse;
import com.bookworm.bookstore.order.repository.OrderRepository;
import com.bookworm.bookstore.payment.domain.Payment;
import com.bookworm.bookstore.payment.domain.PaymentStatus;
import com.bookworm.bookstore.payment.repository.PaymentRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Order history / detail (FR-52, FR-53), confirmation (FR-57) and the admin views (FR-58). */
@Service
@Transactional(readOnly = true)
public class OrderQueryService {

    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final OrderMapper orderMapper;

    public OrderQueryService(OrderRepository orderRepository, PaymentRepository paymentRepository,
                             OrderMapper orderMapper) {
        this.orderRepository = orderRepository;
        this.paymentRepository = paymentRepository;
        this.orderMapper = orderMapper;
    }

    public PageResponse<OrderSummaryResponse> listMine(Long userId, OrderStatus status, Integer page, Integer size) {
        Pageable pageable = PageRequests.of(page, size);
        Page<Order> orders = status == null
                ? orderRepository.findByUserIdOrderByPlacedAtDesc(userId, pageable)
                : orderRepository.findByUserIdAndStatusOrderByPlacedAtDesc(userId, status, pageable);
        return PageResponse.from(orders, orderMapper::toSummary);
    }

    public OrderResponse getMine(Long userId, Long orderId) {
        return orderMapper.toResponse(requireOwn(userId, orderId));
    }

    /** Paid orders only (else INVALID_ORDER_STATE); payment = latest SUCCESS or REFUNDED attempt. */
    public PurchaseConfirmationResponse confirmation(Long userId, Long orderId) {
        Order order = requireOwn(userId, orderId);
        if (!order.getStatus().isPaid()) {
            throw new BusinessRuleException(ErrorCode.INVALID_ORDER_STATE,
                    "Order " + order.getOrderNumber() + " has not been paid");
        }
        Payment payment = paymentRepository.findByOrderIdOrderByInitiatedAtDescIdDesc(orderId).stream()
                .filter(p -> p.getStatus() == PaymentStatus.SUCCESS || p.getStatus() == PaymentStatus.REFUNDED)
                .findFirst().orElse(null);
        return new PurchaseConfirmationResponse(order.getId(), order.getOrderNumber(),
                PurchaseConfirmationResponse.MESSAGE, orderMapper.items(order), order.getTotalAmount(),
                payment == null ? null : payment.getMethod(), payment == null ? null : payment.getTransactionRef(),
                order.getEstimatedDeliveryDate(), order.getPointsEarned());
    }

    public PageResponse<OrderSummaryResponse> adminList(OrderStatus status, Long userId, Integer page, Integer size) {
        Specification<Order> spec = (root, query, cb) -> cb.conjunction();
        if (status != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("status"), status));
        }
        if (userId != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("user").get("id"), userId));
        }
        Pageable pageable = PageRequests.of(page, size,
                Sort.by(Sort.Order.desc("placedAt"), Sort.Order.desc("id")));
        return PageResponse.from(orderRepository.findAll(spec, pageable), orderMapper::toSummary);
    }

    public OrderResponse adminGet(Long orderId) {
        return orderMapper.toResponse(orderRepository.findById(orderId)
                .orElseThrow(() -> NotFoundException.of("Order", orderId)));
    }

    private Order requireOwn(Long userId, Long orderId) {
        return orderRepository.findByIdAndUserId(orderId, userId)
                .orElseThrow(() -> NotFoundException.of("Order", orderId));
    }
}
