package com.bookworm.bookstore.admin.catalog.service;

import com.bookworm.bookstore.common.exception.ConflictException;
import com.bookworm.bookstore.common.exception.ErrorCode;
import com.bookworm.bookstore.common.exception.RequestValidationException;
import com.bookworm.bookstore.common.util.SlugUtil;
import org.springframework.stereotype.Component;

/** Slug rules shared by the admin services: explicit slug or {@link SlugUtil#slugify}, unique per entity. */
@Component
class SlugResolver {

    private final AdminMasterDataQuery query;

    SlugResolver(AdminMasterDataQuery query) {
        this.query = query;
    }

    /**
     * @param explicit  slug from the request (nullable)
     * @param source    text to slugify when {@code explicit} is blank
     * @param current   existing slug on update (kept when {@code explicit} is blank), null on create
     * @param exceptId  id of the row being updated (null on create)
     */
    String resolve(String entity, String explicit, String source, String current, Long exceptId) {
        String slug;
        if (explicit != null && !explicit.isBlank()) {
            slug = explicit;
        } else if (current != null) {
            return current;
        } else {
            slug = SlugUtil.slugify(source);
            if (slug.isEmpty()) {
                throw RequestValidationException.of("slug", "could not be generated from the name; provide a slug");
            }
        }
        if (query.valueTaken(entity, "slug", slug, exceptId)) {
            throw new ConflictException(ErrorCode.SLUG_ALREADY_EXISTS, "Slug '" + slug + "' already exists");
        }
        return slug;
    }
}
