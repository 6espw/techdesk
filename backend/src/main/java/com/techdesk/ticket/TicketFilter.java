package com.techdesk.ticket;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;

/**
 * Optional query parameters of {@code GET /api/tickets}, for example
 * {@code ?status=OPEN&priority=HIGH&unassigned=true&search=printer}.
 * {@code search} matches title and description; {@code unresolved=true} keeps only open,
 * in-progress and on-hold tickets; {@code resolved=true} keeps tickets with a resolution date and
 * {@code resolvedSince=2026-11-01} those resolved on or after that day (both include closed tickets,
 * exactly like the dashboard's "Resolved" figure).
 */
public record TicketFilter(
        TicketStatus status,
        TicketPriority priority,
        Long categoryId,
        Long assigneeId,
        Boolean unassigned,
        Long assetId,
        String search,
        Boolean unresolved,
        Boolean resolved,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate resolvedSince) {

    /** Only a free-text search (used by the global search). */
    public static TicketFilter search(String text) {
        return new TicketFilter(null, null, null, null, null, null, text, null, null, null);
    }
}
