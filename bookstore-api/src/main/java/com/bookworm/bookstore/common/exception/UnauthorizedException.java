package com.bookworm.bookstore.common.exception;

import org.springframework.http.HttpStatus;

/** 401 from application code, e.g. {@code INVALID_CREDENTIALS} on login. */
public class UnauthorizedException extends ApiException {

    public UnauthorizedException(ErrorCode code, String message) {
        super(HttpStatus.UNAUTHORIZED, code, message);
    }
}
