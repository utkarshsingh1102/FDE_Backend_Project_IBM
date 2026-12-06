package com.bookworm.bookstore.store.dto;

import com.bookworm.bookstore.store.domain.Store;

import java.time.Instant;

/** openapi {@code Store}. */
public record StoreResponse(Long id, String code, String name, String description, boolean active, boolean isDefault,
                            long catalogCount, Instant createdAt) {

    public static StoreResponse from(Store s, long catalogCount) {
        return new StoreResponse(s.getId(), s.getCode(), s.getName(), s.getDescription(), s.isActive(),
                s.isDefault(), catalogCount, s.getCreatedAt());
    }
}
