package com.techdesk.notification;

import java.time.Duration;
import java.util.List;
import java.util.Locale;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * {@code techdesk.mail.*} settings (see application.yml). The SMTP server itself is configured
 * with the standard {@code spring.mail.*} properties, so any provider can be used.
 *
 * @param enabled           master switch; when false no e-mail is ever sent
 * @param allowedRecipients the only addresses that may receive e-mail (explicit, consenting testers)
 */
@ConfigurationProperties("techdesk.mail")
public record NotificationProperties(
        boolean enabled,
        String fromAddress,
        String fromName,
        List<String> allowedRecipients,
        String appUrl,
        int maxAttempts,
        Duration retryDelay,
        Escalation escalation) {

    public NotificationProperties {
        allowedRecipients = allowedRecipients == null ? List.of() : allowedRecipients.stream()
                .map(address -> address.trim().toLowerCase(Locale.ROOT))
                .filter(address -> !address.isEmpty())
                .toList();
        appUrl = appUrl == null ? "" : appUrl.replaceAll("/+$", "");
        maxAttempts = Math.max(1, maxAttempts);
        retryDelay = retryDelay == null ? Duration.ZERO : retryDelay;
        escalation = escalation == null
                ? new Escalation(Duration.ofHours(4), Duration.ofHours(72), 30, Duration.ofHours(24), true, true)
                : escalation;
    }

    /**
     * Thresholds of the scheduled checks (the schedules themselves are cron properties).
     *
     * @param unassignedAfter an open ticket without assignee is escalated after this time
     * @param overdueAfter    an unresolved ticket is reported as overdue after this time
     * @param warrantyDays    warn this many days before a warranty expires
     * @param lookback        only tickets that crossed a threshold within this period are escalated
     *                        (prevents a flood of alerts for old tickets)
     * @param inAppEnabled    scheduled escalations create in-app notifications (independent of SMTP)
     * @param emailEnabled    scheduled escalations and warranty alerts are also e-mailed
     *                        (only when e-mail delivery itself is enabled)
     */
    public record Escalation(Duration unassignedAfter, Duration overdueAfter, int warrantyDays, Duration lookback,
                             boolean inAppEnabled, boolean emailEnabled) {

        public Escalation {
            lookback = lookback == null ? Duration.ofHours(24) : lookback;
        }
    }
}
