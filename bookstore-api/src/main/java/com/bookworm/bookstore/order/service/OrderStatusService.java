package com.bookworm.bookstore.order.service;

import com.bookworm.bookstore.catalog.repository.BookRepository;
import com.bookworm.bookstore.common.events.OrderStatusChangedEvent;
import com.bookworm.bookstore.common.exception.BusinessRuleException;
import com.bookworm.bookstore.common.exception.ErrorCode;
import com.bookworm.bookstore.common.pricing.PolicyProvider;
import com.bookworm.bookstore.common.pricing.PricingCalculator;
import com.bookworm.bookstore.order.domain.Order;
import com.bookworm.bookstore.order.domain.OrderItem;
import com.bookworm.bookstore.order.domain.OrderStatus;
import com.bookworm.bookstore.order.domain.OrderStatusHistory;
import com.bookworm.bookstore.order.repository.OrderRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

/**
 * The only place that changes {@code orders.status} (BR-ORD-1). Applies the order-side effects of 02 §3.1 and
 * publishes {@link OrderStatusChangedEvent} for the other modules.
 */
@Service
public class OrderStatusService {

    private static final Logger log = LoggerFactory.getLogger(OrderStatusService.class);

    private final OrderRepository orderRepository;
    private final BookRepository bookRepository;
    private final PricingCalculator pricingCalculator;
    private final PolicyProvider policyProvider;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public OrderStatusService(OrderRepository orderRepository, BookRepository bookRepository,
                              PricingCalculator pricingCalculator, PolicyProvider policyProvider,
                              ApplicationEventPublisher events, Clock clock) {
        this.orderRepository = orderRepository;
        this.bookRepository = bookRepository;
        this.pricingCalculator = pricingCalculator;
        this.policyProvider = policyProvider;
        this.events = events;
        this.clock = clock;
    }

    /**
     * Moves {@code order} to {@code target}.
     * <p>
     * The stock / copies-sold counters are WP0 bulk updates that clear the persistence context, so the order is
     * saved first and is <b>detached</b> when this method returns: callers must reload it by id.
     *
     * @param actorUserId null = system
     * @return the order id
     * @throws BusinessRuleException INVALID_STATUS_TRANSITION when the lifecycle does not allow the move
     */
    @Transactional
    public Long transition(Order order, OrderStatus target, Long actorUserId, String note) {
        OrderStatus from = order.getStatus();
        if (from == null || !from.canTransitionTo(target)) {
            throw new BusinessRuleException(ErrorCode.INVALID_STATUS_TRANSITION,
                    "Order " + order.getOrderNumber() + " cannot move from " + from + " to " + target);
        }
        Instant now = Instant.now(clock);
        order.setStatus(target);
        switch (target) {
            case CONFIRMED -> {
                order.setConfirmedAt(now);
                order.setPointsEarned(pricingCalculator.pointsToEarn(order.getTotalAmount(), policyProvider.current()));
            }
            case SHIPPED -> order.setShippedAt(now);
            case DELIVERED -> order.setDeliveredAt(now);
            case CANCELLED -> order.setCancelledAt(now);
            case RETURN_REQUESTED -> order.setReturnRequestedAt(now);
            case RETURNED -> order.setReturnedAt(now);
            default -> {
            }
        }
        OrderStatusHistory history = new OrderStatusHistory();
        history.setOrder(order);
        history.setFromStatus(from);
        history.setToStatus(target);
        history.setNote(note);
        history.setChangedByUserId(actorUserId);
        history.setChangedAt(now);
        order.getStatusHistory().add(history);

        Long orderId = order.getId();
        Long userId = order.getUser().getId();
        List<Line> lines = order.getItems().stream().map(Line::of).toList();
        orderRepository.saveAndFlush(order);

        // counters (bulk updates; they flush and clear the persistence context)
        switch (target) {
            case CONFIRMED -> lines.forEach(l -> bookRepository.incrementCopiesSold(l.bookId(), l.quantity()));
            case CANCELLED -> {
                lines.forEach(l -> bookRepository.incrementStock(l.bookId(), l.quantity()));
                if (from == OrderStatus.CONFIRMED) {
                    lines.forEach(l -> bookRepository.decrementCopiesSold(l.bookId(), l.quantity()));
                }
            }
            case RETURNED -> lines.forEach(l -> {
                bookRepository.incrementStock(l.bookId(), l.quantity());
                bookRepository.decrementCopiesSold(l.bookId(), l.quantity());
            });
            default -> {
            }
        }
        log.info("order id={} {}→{} actor={}", orderId, from, target, actorUserId == null ? "system" : actorUserId);
        events.publishEvent(new OrderStatusChangedEvent(orderId, userId, from, target, now));
        return orderId;
    }

    private record Line(Long bookId, int quantity) {
        static Line of(OrderItem i) {
            return new Line(i.getBook().getId(), i.getQuantity());
        }
    }
}
