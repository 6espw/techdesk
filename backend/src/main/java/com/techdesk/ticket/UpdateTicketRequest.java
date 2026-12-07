package com.techdesk.ticket;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code PUT /api/tickets/{id}} (staff only). Status and assignee have their own
 * endpoints because they follow extra rules.
 */
public record UpdateTicketRequest(
        @NotBlank @Size(max = 200) String title,
        @NotBlank @Size(max = 10000) String description,
        @NotNull TicketPriority priority,
        @NotNull Long categoryId,
        Long assetId) {
}
