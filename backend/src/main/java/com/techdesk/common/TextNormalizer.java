package com.techdesk.common;

import java.util.Locale;

/**
 * Small helpers that keep text input consistent before it is stored.
 */
public final class TextNormalizer {

    private TextNormalizer() {
    }

    /** Trims the value and turns blank input into {@code null} (for optional fields). */
    public static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /** E-mail addresses are stored lowercase so that log-in is case-insensitive. */
    public static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
