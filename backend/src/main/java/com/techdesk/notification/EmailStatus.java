package com.techdesk.notification;

/**
 * Delivery state of one e-mail. {@code ACCEPTED} means the SMTP server accepted the message;
 * it does NOT confirm that it reached the recipient's inbox.
 */
public enum EmailStatus {
    PENDING,
    ACCEPTED,
    FAILED,
    /** Not sent on purpose: delivery disabled, synthetic address or recipient not allowlisted. */
    SKIPPED
}
