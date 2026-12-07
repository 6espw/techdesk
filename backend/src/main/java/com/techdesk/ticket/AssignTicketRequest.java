package com.techdesk.ticket;

/** Body of {@code PUT /api/tickets/{id}/assignee}. {@code null} removes the assignee. */
public record AssignTicketRequest(Long assigneeId) {
}
