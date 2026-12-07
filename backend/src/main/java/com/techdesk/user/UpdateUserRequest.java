package com.techdesk.user;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code PUT /api/users/{id}}. The e-mail address (log-in name) cannot be changed.
 * Users are deactivated ({@code active = false}) instead of deleted.
 */
public record UpdateUserRequest(
        @NotBlank @Size(max = 150) String fullName,
        @NotNull Role role,
        @Size(max = 100) String department,
        @NotNull Boolean active) {
}
