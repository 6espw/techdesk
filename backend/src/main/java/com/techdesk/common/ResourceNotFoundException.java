package com.techdesk.common;

/**
 * Thrown when a requested record does not exist (or the caller may not know it exists).
 * Translated to HTTP 404 by {@link GlobalExceptionHandler}.
 */
public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String resourceName, Long id) {
        super(resourceName + " " + id + " was not found");
    }
}
