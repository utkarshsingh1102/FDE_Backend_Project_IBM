package com.bookworm.bookstore.common.dto;

/** One entry of ProblemDetail {@code errors[]}. */
public record FieldErrorResponse(String field, String message) {
}
