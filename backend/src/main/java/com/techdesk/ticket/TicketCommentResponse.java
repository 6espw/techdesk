package com.techdesk.ticket;

import java.time.Instant;

import com.techdesk.user.UserSummary;

public record TicketCommentResponse(Long id, UserSummary author, String body, boolean internal, Instant createdAt) {

    public static TicketCommentResponse from(TicketComment comment) {
        return new TicketCommentResponse(comment.getId(), UserSummary.from(comment.getAuthor()), comment.getBody(),
                comment.isInternal(), comment.getCreatedAt());
    }
}
