package com.techdesk.notification;

import java.time.Instant;

public record InAppNotificationResponse(
        Long id,
        NotificationType type,
        String title,
        Long ticketId,
        boolean read,
        Instant createdAt) {

    public static InAppNotificationResponse from(InAppNotification notification) {
        return new InAppNotificationResponse(notification.getId(), notification.getType(), notification.getTitle(),
                notification.getTicketId(), notification.getReadAt() != null, notification.getCreatedAt());
    }
}
