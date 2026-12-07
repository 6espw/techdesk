package com.techdesk.user;

import java.time.Instant;

/** Account events for e-mail notifications. They never contain a password. */
public final class UserEvents {

    private UserEvents() {
    }

    public record AccountCreated(Long userId) {
    }

    public record PasswordReset(Long userId, Instant resetAt) {
    }

    /** The account was deactivated or deleted: its open sessions must end. */
    public record AccessRevoked(Long userId) {
    }
}
