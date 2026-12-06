package com.bookworm.bookstore.common.dto;

import com.bookworm.bookstore.catalog.domain.Category;

public record CategoryRef(Long id, String name, String slug) {

    public static CategoryRef from(Category c) {
        return new CategoryRef(c.getId(), c.getName(), c.getSlug());
    }
}
