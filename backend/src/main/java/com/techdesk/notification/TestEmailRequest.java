package com.techdesk.notification;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of {@code POST /api/notifications/test}. */
public record TestEmailRequest(@NotBlank @Email @Size(max = 255) String recipient) {
}
