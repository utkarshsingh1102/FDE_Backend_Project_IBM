package com.bookworm.bookstore.order.listener;

import com.bookworm.bookstore.common.events.PaymentSucceededEvent;
import com.bookworm.bookstore.common.exception.NotFoundException;
import com.bookworm.bookstore.order.domain.Order;
import com.bookworm.bookstore.order.domain.OrderStatus;
import com.bookworm.bookstore.order.repository.OrderRepository;
import com.bookworm.bookstore.order.service.OrderStatusService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Payment success confirms a PENDING_PAYMENT order (same transaction as the payment completion). */
@Component
public class OrderEventListener {

    private static final Logger log = LoggerFactory.getLogger(OrderEventListener.class);

    private final OrderRepository orderRepository;
    private final OrderStatusService orderStatusService;

    public OrderEventListener(OrderRepository orderRepository, OrderStatusService orderStatusService) {
        this.orderRepository = orderRepository;
        this.orderStatusService = orderStatusService;
    }

    @EventListener
    public void onPaymentSucceeded(PaymentSucceededEvent event) {
        Order order = orderRepository.findById(event.orderId())
                .orElseThrow(() -> NotFoundException.of("Order", event.orderId()));
        if (order.getStatus() != OrderStatus.PENDING_PAYMENT) {
            log.warn("payment id={} succeeded for order id={} in status {}; no transition", event.paymentId(),
                    event.orderId(), order.getStatus());
            return;
        }
        orderStatusService.transition(order, OrderStatus.CONFIRMED, null, "Payment successful");
    }
}
