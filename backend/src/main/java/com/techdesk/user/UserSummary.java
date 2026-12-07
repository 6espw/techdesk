package com.techdesk.user;

/**
 * Short form of a user, embedded in tickets, comments and assets.
 */
public record UserSummary(Long id, String fullName, String email) {

    /** Returns {@code null} for a missing user (for example an unassigned ticket). */
    public static UserSummary from(User user) {
        if (user == null) {
            return null;
        }
        return new UserSummary(user.getId(), user.getFullName(), user.getEmail());
    }
}
