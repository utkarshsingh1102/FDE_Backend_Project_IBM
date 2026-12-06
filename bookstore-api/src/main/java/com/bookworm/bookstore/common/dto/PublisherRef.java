package com.bookworm.bookstore.common.dto;

import com.bookworm.bookstore.catalog.domain.Publisher;

public record PublisherRef(Long id, String name) {

    public static PublisherRef from(Publisher p) {
        return new PublisherRef(p.getId(), p.getName());
    }
}
