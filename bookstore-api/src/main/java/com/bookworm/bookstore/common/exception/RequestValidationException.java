package com.bookworm.bookstore.common.exception;

import com.bookworm.bookstore.common.dto.FieldErrorResponse;
import org.springframework.http.HttpStatus;

import java.util.List;

/** 400 {@code VALIDATION_FAILED} for cross-field rules (Luhn, card expiry, minPrice &gt; maxPrice, ...). */
public class RequestValidationException extends ApiException {

    public RequestValidationException(List<FieldErrorResponse> errors) {
        super(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED, "Request validation failed", errors);
    }

    public static RequestValidationException of(String field, String message) {
        return new RequestValidationException(List.of(new FieldErrorResponse(field, message)));
    }
}
