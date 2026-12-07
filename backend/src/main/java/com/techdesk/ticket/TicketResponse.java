package com.techdesk.ticket;

import java.time.Instant;

import com.techdesk.asset.AssetSummary;
import com.techdesk.user.UserSummary;

public record TicketResponse(
        Long id,
        String title,
        String description,
        TicketStatus status,
        TicketPriority priority,
        TicketCategoryResponse category,
        UserSummary requester,
        UserSummary assignee,
        AssetSummary asset,
        Long version,
        Instant createdAt,
        Instant updatedAt,
        Instant resolvedAt,
        Instant closedAt) {

    public static TicketResponse from(Ticket ticket) {
        return new TicketResponse(
                ticket.getId(),
                ticket.getTitle(),
                ticket.getDescription(),
                ticket.getStatus(),
                ticket.getPriority(),
                TicketCategoryResponse.from(ticket.getCategory()),
                UserSummary.from(ticket.getRequester()),
                UserSummary.from(ticket.getAssignee()),
                AssetSummary.from(ticket.getAsset()),
                ticket.getVersion(),
                ticket.getCreatedAt(),
                ticket.getUpdatedAt(),
                ticket.getResolvedAt(),
                ticket.getClosedAt());
    }
}
