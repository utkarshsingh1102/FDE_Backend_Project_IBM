package com.bookworm.bookstore.common.events;

/** Published by WP1 after a user is saved. Consumed synchronously (same transaction) with {@code @EventListener}. */
public record UserRegisteredEvent(Long userId) {
}
