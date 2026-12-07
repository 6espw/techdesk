package com.techdesk.user;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code POST /api/users}. BCrypt only uses the first 72 bytes of a password,
 * hence the maximum length.
 */
public record CreateUserRequest(
        @NotBlank @Email @Size(max = 255) String email,
        @NotBlank @Size(max = 150) String fullName,
        @NotNull Role role,
        @Size(max = 100) String department,
        @NotBlank @Size(min = 8, max = 72) String password) {
}
