package com.techdesk.notification;

import java.time.Instant;

/** One history entry. {@code sentAt} is when the SMTP server accepted the message. */
public record EmailNotificationResponse(
        Long id,
        NotificationType type,
        EmailStatus status,
        String recipientEmail,
        String subject,
        Long ticketId,
        Long assetId,
        int attempts,
        String lastError,
        Instant createdAt,
        Instant sentAt) {

    public static EmailNotificationResponse from(EmailNotification notification) {
        return new EmailNotificationResponse(
                notification.getId(),
                notification.getType(),
                notification.getStatus(),
                notification.getRecipientEmail(),
                notification.getSubject(),
                notification.getTicketId(),
                notification.getAssetId(),
                notification.getAttempts(),
                notification.getLastError(),
                notification.getCreatedAt(),
                notification.getSentAt());
    }
}
