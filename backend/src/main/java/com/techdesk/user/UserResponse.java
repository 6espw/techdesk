package com.techdesk.user;

import java.time.Instant;

/**
 * User as returned by the API. The password hash is deliberately not part of it.
 */
public record UserResponse(
        Long id,
        String email,
        String fullName,
        Role role,
        String department,
        boolean active,
        Instant createdAt,
        Instant updatedAt) {

    public static UserResponse from(User user) {
        return new UserResponse(
                user.getId(),
                user.getEmail(),
                user.getFullName(),
                user.getRole(),
                user.getDepartment(),
                user.isActive(),
                user.getCreatedAt(),
                user.getUpdatedAt());
    }
}
