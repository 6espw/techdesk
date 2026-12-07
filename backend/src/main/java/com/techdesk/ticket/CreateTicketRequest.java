package com.techdesk.ticket;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code POST /api/tickets}. The requester is always the logged-in user.
 * {@code assetId} is optional; regular users may only link assets assigned to them.
 */
public record CreateTicketRequest(
        @NotBlank @Size(max = 200) String title,
        @NotBlank @Size(max = 10000) String description,
        @NotNull TicketPriority priority,
        @NotNull Long categoryId,
        Long assetId) {
}
