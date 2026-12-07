package com.techdesk.common;

/**
 * Thrown when a request clashes with existing data, for example a duplicate e-mail
 * address or an IP/MAC address already used by another device. Translated to HTTP 409.
 */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
