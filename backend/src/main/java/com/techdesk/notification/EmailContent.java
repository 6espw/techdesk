package com.techdesk.notification;

/** Subject plus HTML and plain-text body of an e-mail (the plain text is the fallback part). */
public record EmailContent(String subject, String html, String text) {
}
