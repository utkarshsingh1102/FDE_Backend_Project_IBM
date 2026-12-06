package com.bookworm.bookstore.store.dto;

import com.bookworm.bookstore.store.domain.Catalog;
import com.bookworm.bookstore.store.domain.CatalogVisibility;

/** openapi {@code Catalog}. */
public record CatalogResponse(Long id, Long storeId, String name, String slug, String description,
                              CatalogVisibility visibility, boolean active, long bookCount) {

    public static CatalogResponse from(Catalog c, long bookCount) {
        return new CatalogResponse(c.getId(), c.getStore().getId(), c.getName(), c.getSlug(), c.getDescription(),
                c.getVisibility(), c.isActive(), bookCount);
    }
}
