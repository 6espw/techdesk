package com.techdesk.user;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of {@code PUT /api/users/{id}/password}: an administrator sets a new password. */
public record ResetPasswordRequest(@NotBlank @Size(min = 8, max = 72) String password) {
}
