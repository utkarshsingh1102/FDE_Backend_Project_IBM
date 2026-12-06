package com.bookworm.bookstore.wallet.listener;

import com.bookworm.bookstore.common.events.OrderPlacedEvent;
import com.bookworm.bookstore.common.events.OrderStatusChangedEvent;
import com.bookworm.bookstore.common.events.UserRegisteredEvent;
import com.bookworm.bookstore.common.exception.NotFoundException;
import com.bookworm.bookstore.order.domain.Order;
import com.bookworm.bookstore.order.domain.OrderStatus;
import com.bookworm.bookstore.order.repository.OrderRepository;
import com.bookworm.bookstore.wallet.service.GiftPointService;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Synchronous (same transaction) reactions of the wallet / gift points module (03 §5, 02 §3.1). */
@Component
public class WalletEventListener {

    private final GiftPointService giftPointService;
    private final OrderRepository orderRepository;

    public WalletEventListener(GiftPointService giftPointService, OrderRepository orderRepository) {
        this.giftPointService = giftPointService;
        this.orderRepository = orderRepository;
    }

    @EventListener
    public void onUserRegistered(UserRegisteredEvent event) {
        giftPointService.grantWelcomeBonus(event.userId());
    }

    @EventListener
    public void onOrderPlaced(OrderPlacedEvent event) {
        if (event.pointsRedeemed() <= 0) {
            return;
        }
        giftPointService.redeem(event.userId(), event.orderId(), event.pointsRedeemed(),
                orderNumber(event.orderId()));
    }

    @EventListener
    public void onOrderStatusChanged(OrderStatusChangedEvent event) {
        OrderStatus to = event.to();
        if (to == OrderStatus.CONFIRMED) {
            Order order = load(event.orderId());
            giftPointService.earn(event.userId(), order.getId(), order.getPointsEarned(), order.getOrderNumber());
        } else if (to == OrderStatus.CANCELLED || to == OrderStatus.RETURNED) {
            Order order = load(event.orderId());
            giftPointService.restore(event.userId(), order.getId(), order.getPointsRedeemed(),
                    order.getOrderNumber());
            if (event.from() != null && event.from().isPaid() && order.getPointsEarned() > 0) {
                giftPointService.reverse(event.userId(), order.getId(), order.getPointsEarned(),
                        order.getOrderNumber());
            }
        }
    }

    private String orderNumber(Long orderId) {
        return orderRepository.findById(orderId).map(Order::getOrderNumber).orElse(String.valueOf(orderId));
    }

    private Order load(Long orderId) {
        return orderRepository.findById(orderId).orElseThrow(() -> NotFoundException.of("Order", orderId));
    }
}
