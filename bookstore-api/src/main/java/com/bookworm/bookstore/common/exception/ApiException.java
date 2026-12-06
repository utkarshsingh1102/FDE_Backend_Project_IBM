package com.bookworm.bookstore.common.exception;

import com.bookworm.bookstore.common.dto.FieldErrorResponse;
import org.springframework.http.HttpStatus;

import java.util.List;

/**
 * Base of all application exceptions. {@code GlobalExceptionHandler} renders it as a ProblemDetail with
 * {@link #getStatus()}, {@code code} = {@link #getCode()} and {@code detail} = {@link #getMessage()}.
 */
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final ErrorCode code;
    private final List<FieldErrorResponse> errors;

    public ApiException(HttpStatus status, ErrorCode code, String message) {
        this(status, code, message, List.of());
    }

    public ApiException(HttpStatus status, ErrorCode code, String message, List<FieldErrorResponse> errors) {
        super(message);
        this.status = status;
        this.code = code;
        this.errors = errors == null ? List.of() : List.copyOf(errors);
    }

    public HttpStatus getStatus() {
        return status;
    }

    public ErrorCode getCode() {
        return code;
    }

    public List<FieldErrorResponse> getErrors() {
        return errors;
    }
}
