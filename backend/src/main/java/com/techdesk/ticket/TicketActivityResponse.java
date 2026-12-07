package com.techdesk.ticket;

import java.time.Instant;

import com.techdesk.user.UserSummary;

public record TicketActivityResponse(
        Long id,
        ActivityType activityType,
        String oldValue,
        String newValue,
        UserSummary actor,
        Instant createdAt) {

    public static TicketActivityResponse from(TicketActivity activity) {
        return new TicketActivityResponse(activity.getId(), activity.getActivityType(), activity.getOldValue(),
                activity.getNewValue(), UserSummary.from(activity.getActor()), activity.getCreatedAt());
    }
}
