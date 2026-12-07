package com.techdesk.notification;

/**
 * A rendered e-mail for one recipient, ready for {@link EmailDeliveryService}.
 *
 * @param dedupKey identifies the event; together with the recipient it is unique, so the same
 *                 event never produces two e-mails for one person
 */
public record EmailMessage(
        NotificationType type,
        String dedupKey,
        String recipientEmail,
        Long recipientUserId,
        Long ticketId,
        Long assetId,
        EmailContent content) {
}
