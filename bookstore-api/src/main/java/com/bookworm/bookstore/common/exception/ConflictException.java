package com.bookworm.bookstore.common.exception;

import org.springframework.http.HttpStatus;

/** 409 with a conflict code such as {@code EMAIL_ALREADY_REGISTERED}, {@code DUPLICATE_REVIEW}. */
public class ConflictException extends ApiException {

    public ConflictException(ErrorCode code, String message) {
        super(HttpStatus.CONFLICT, code, message);
    }
}
