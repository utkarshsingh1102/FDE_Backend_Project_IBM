package com.bookworm.bookstore.catalog.service;

import com.bookworm.bookstore.common.exception.ApiException;
import com.bookworm.bookstore.common.exception.ErrorCode;
import org.springframework.http.HttpStatus;

import java.util.Locale;

/** Sort keys of {@code GET /books} (FR-11). */
public enum BookSort {
    RELEVANCE, PRICE_ASC, PRICE_DESC, RATING, NEWEST, BESTSELLING;

    /** Parses {@code relevance|price_asc|price_desc|rating|newest|bestselling}; null/blank → RELEVANCE. */
    public static BookSort parse(String value) {
        if (value == null || value.isBlank()) {
            return RELEVANCE;
        }
        try {
            return valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.MALFORMED_REQUEST,
                    "Unknown sort '" + value + "'; expected relevance, price_asc, price_desc, rating, newest or bestselling");
        }
    }
}
