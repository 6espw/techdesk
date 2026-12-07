package com.techdesk.ticket;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Body for creating or updating a category. {@code active} is optional and defaults to true.
 */
public record TicketCategoryRequest(
        @NotBlank @Size(max = 100) String name,
        @Size(max = 255) String description,
        Boolean active) {
}
