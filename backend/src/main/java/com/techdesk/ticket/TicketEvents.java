package com.techdesk.ticket;

/**
 * Events published by the ticket services. The notification module handles them only AFTER
 * the database transaction has committed, so a failing e-mail never affects a ticket.
 * {@code actorId} is the user who caused the event; they are not notified about their own action.
 */
public final class TicketEvents {

    private TicketEvents() {
    }

    public record TicketCreated(Long ticketId, Long actorId) {
    }

    /** {@code version} identifies this change, so each (re)assignment is notified exactly once. */
    public record TicketAssigned(Long ticketId, Long previousAssigneeId, Long newAssigneeId, Long actorId,
                                 Long version) {
    }

    public record TicketStatusChanged(Long ticketId, TicketStatus oldStatus, TicketStatus newStatus, Long actorId,
                                      Long version) {
    }

    /** The priority of an existing ticket was raised to CRITICAL. */
    public record TicketBecameCritical(Long ticketId, Long actorId) {
    }

    public record CommentAdded(Long ticketId, Long commentId, boolean internal, Long actorId) {
    }
}
