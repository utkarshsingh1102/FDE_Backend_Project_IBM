package com.bookworm.bookstore.common.exception;

import org.springframework.http.HttpStatus;

import java.util.Locale;

/** Stable machine-readable error codes (01-requirements-analysis §7), carried as ProblemDetail property {@code code}. */
public enum ErrorCode {
    // 400
    VALIDATION_FAILED(HttpStatus.BAD_REQUEST),
    MALFORMED_REQUEST(HttpStatus.BAD_REQUEST),
    // 401
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED),
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED),
    TOKEN_REVOKED(HttpStatus.UNAUTHORIZED),
    // 403
    FORBIDDEN(HttpStatus.FORBIDDEN),
    // 404
    NOT_FOUND(HttpStatus.NOT_FOUND),
    // 409
    EMAIL_ALREADY_REGISTERED(HttpStatus.CONFLICT),
    DUPLICATE_REVIEW(HttpStatus.CONFLICT),
    ISBN_ALREADY_EXISTS(HttpStatus.CONFLICT),
    SLUG_ALREADY_EXISTS(HttpStatus.CONFLICT),
    COUPON_CODE_EXISTS(HttpStatus.CONFLICT),
    PAYMENT_ALREADY_COMPLETED(HttpStatus.CONFLICT),
    RESOURCE_IN_USE(HttpStatus.CONFLICT),
    CATALOG_NOT_EMPTY(HttpStatus.CONFLICT),
    CONCURRENT_MODIFICATION(HttpStatus.CONFLICT),
    // 422
    OUT_OF_STOCK(HttpStatus.UNPROCESSABLE_CONTENT),
    QUANTITY_LIMIT_EXCEEDED(HttpStatus.UNPROCESSABLE_CONTENT),
    CART_EMPTY(HttpStatus.UNPROCESSABLE_CONTENT),
    COUPON_INVALID(HttpStatus.UNPROCESSABLE_CONTENT),
    COUPON_EXPIRED(HttpStatus.UNPROCESSABLE_CONTENT),
    COUPON_MIN_ORDER_NOT_MET(HttpStatus.UNPROCESSABLE_CONTENT),
    COUPON_USAGE_EXCEEDED(HttpStatus.UNPROCESSABLE_CONTENT),
    POINTS_INSUFFICIENT(HttpStatus.UNPROCESSABLE_CONTENT),
    POINTS_REDEEM_LIMIT_EXCEEDED(HttpStatus.UNPROCESSABLE_CONTENT),
    INVALID_ORDER_STATE(HttpStatus.UNPROCESSABLE_CONTENT),
    INVALID_STATUS_TRANSITION(HttpStatus.UNPROCESSABLE_CONTENT),
    CANCELLATION_WINDOW_EXPIRED(HttpStatus.UNPROCESSABLE_CONTENT),
    RETURN_WINDOW_EXPIRED(HttpStatus.UNPROCESSABLE_CONTENT),
    ADDRESS_CHANGE_REPRICES_ORDER(HttpStatus.UNPROCESSABLE_CONTENT),
    PAYMENT_METHOD_DETAILS_REQUIRED(HttpStatus.UNPROCESSABLE_CONTENT),
    // 500
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR);

    private final HttpStatus status;

    ErrorCode(HttpStatus status) {
        this.status = status;
    }

    /** The HTTP status this code is normally returned with. */
    public HttpStatus status() {
        return status;
    }

    /** {@code https://bookworm.example.com/problems/<code-lower-kebab>} path segment, e.g. {@code not-found}. */
    public String slug() {
        return toSlug(name());
    }

    public static String toSlug(String code) {
        return code.toLowerCase(Locale.ROOT).replace('_', '-');
    }
}
