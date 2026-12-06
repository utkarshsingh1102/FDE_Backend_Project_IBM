package com.bookworm.bookstore.common.exception;

import org.springframework.http.HttpStatus;

/** 422 Unprocessable Content with a business-rule code such as {@code OUT_OF_STOCK}. */
public class BusinessRuleException extends ApiException {

    public BusinessRuleException(ErrorCode code, String message) {
        super(HttpStatus.UNPROCESSABLE_CONTENT, code, message);
    }
}
