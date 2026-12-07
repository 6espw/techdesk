package com.techdesk.common;

/**
 * Thrown when a syntactically valid request breaks a business rule, for example an
 * invalid ticket status transition. Translated to HTTP 400.
 */
public class BusinessRuleException extends RuntimeException {

    public BusinessRuleException(String message) {
        super(message);
    }
}
