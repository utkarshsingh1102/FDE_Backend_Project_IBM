package com.bookworm.bookstore.common.dto;

import com.bookworm.bookstore.catalog.domain.Author;

public record AuthorRef(Long id, String name, String slug) {

    public static AuthorRef from(Author a) {
        return new AuthorRef(a.getId(), a.getName(), a.getSlug());
    }
}
