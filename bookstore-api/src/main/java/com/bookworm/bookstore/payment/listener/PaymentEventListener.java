package com.bookworm.bookstore.payment.listener;

import com.bookworm.bookstore.common.events.OrderStatusChangedEvent;
import com.bookworm.bookstore.order.domain.OrderStatus;
import com.bookworm.bookstore.payment.service.RefundService;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Automatic refunds on cancellation and on admin-confirmed return (FR-63). */
@Component
public class PaymentEventListener {

    private final RefundService refundService;

    public PaymentEventListener(RefundService refundService) {
        this.refundService = refundService;
    }

    @EventListener
    public void onOrderStatusChanged(OrderStatusChangedEvent event) {
        if (event.to() == OrderStatus.CANCELLED) {
            refundService.refundOrder(event.orderId(), "Order cancelled");
        } else if (event.to() == OrderStatus.RETURNED) {
            refundService.refundOrder(event.orderId(), "Order returned");
        }
    }
}
