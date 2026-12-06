package com.bookworm.bookstore.cart.listener;

import com.bookworm.bookstore.cart.repository.CartRepository;
import com.bookworm.bookstore.common.events.OrderPlacedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Empties the basket once an order has been placed from it (same transaction as the placement). */
@Component
public class CartEventListener {

    private static final Logger log = LoggerFactory.getLogger(CartEventListener.class);

    private final CartRepository cartRepository;

    public CartEventListener(CartRepository cartRepository) {
        this.cartRepository = cartRepository;
    }

    @EventListener
    public void onOrderPlaced(OrderPlacedEvent event) {
        cartRepository.findByUserId(event.userId()).ifPresent(cart -> {
            int lines = cart.getItems().size();
            cart.getItems().clear();
            cartRepository.saveAndFlush(cart);
            log.info("cart cleared user={} order={} lines={}", event.userId(), event.orderId(), lines);
        });
    }
}
