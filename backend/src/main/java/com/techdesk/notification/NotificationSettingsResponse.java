package com.techdesk.notification;

import java.util.List;

/** Notification configuration shown to administrators. Contains no credentials. */
public record NotificationSettingsResponse(
        boolean deliveryEnabled,
        String smtpHost,
        int smtpPort,
        String senderAddress,
        String senderName,
        List<String> allowedRecipients,
        long unassignedAfterHours,
        long overdueAfterHours,
        int warrantyAlertDays) {
}
