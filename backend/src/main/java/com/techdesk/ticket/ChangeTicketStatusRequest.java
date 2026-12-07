package com.techdesk.ticket;

import jakarta.validation.constraints.NotNull;

/** Body of {@code PUT /api/tickets/{id}/status}. */
public record ChangeTicketStatusRequest(@NotNull TicketStatus status) {
}
