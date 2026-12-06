package com.bookworm.bookstore.common.exception;

import org.springframework.http.HttpStatus;

/** 404 {@code NOT_FOUND}. Also used for resources owned by another user (never 403). */
public class NotFoundException extends ApiException {

    public NotFoundException(String message) {
        super(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, message);
    }

    /** {@code NotFoundException.of("Book", 999)} → "Book 999 not found". */
    public static NotFoundException of(String resource, Object id) {
        return new NotFoundException(resource + " " + id + " not found");
    }
}
