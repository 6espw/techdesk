package com.techdesk.notification;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Scheduled escalations (unassigned and overdue tickets) and warranty alerts. Schedules and
 * thresholds come from {@code techdesk.mail.escalation.*}.
 *
 * <p>In-app escalations and scheduled e-mails are switched independently:
 * <ul>
 *   <li>in-app notifications: {@code escalation.in-app-enabled} (works without SMTP);</li>
 *   <li>e-mails: {@code techdesk.mail.enabled} and {@code escalation.email-enabled}.</li>
 * </ul>
 * Each alert is stored once per recipient (duplicate keys), and only recent threshold crossings
 * are considered (look-back window), so old tickets never cause a burst of notifications.
 */
@Component
public class NotificationScheduler {

    private static final Logger log = LoggerFactory.getLogger(NotificationScheduler.class);

    private final NotificationComposer composer;
    private final EmailDeliveryService deliveryService;
    private final InAppNotificationService inAppService;
    private final NotificationProperties properties;

    public NotificationScheduler(NotificationComposer composer, EmailDeliveryService deliveryService,
                                 InAppNotificationService inAppService, NotificationProperties properties) {
        this.composer = composer;
        this.deliveryService = deliveryService;
        this.inAppService = inAppService;
        this.properties = properties;
    }

    @Scheduled(cron = "${techdesk.mail.escalation.ticket-cron:0 0 * * * *}")
    public void escalateTickets() {
        boolean inApp = properties.escalation().inAppEnabled();
        boolean email = emailEnabled();
        if (!inApp && !email) {
            return;
        }
        run("ticket escalation", () -> {
            List<EmailMessage> messages = composer.ticketEscalations(Instant.now());
            if (inApp) {
                inAppService.record(messages, null);
            }
            if (email) {
                deliveryService.deliverAll(messages);
            }
        });
    }

    /** Warranty alerts concern assets, not tickets, so they are e-mail only. */
    @Scheduled(cron = "${techdesk.mail.escalation.warranty-cron:0 0 7 * * *}")
    public void warnAboutWarranties() {
        if (emailEnabled()) {
            run("warranty alert", () -> deliveryService.deliverAll(composer.warrantyAlerts(LocalDate.now())));
        }
    }

    private boolean emailEnabled() {
        return properties.enabled() && properties.escalation().emailEnabled();
    }

    private static void run(String job, Runnable work) {
        try {
            work.run();
        } catch (RuntimeException e) {
            log.warn("Scheduled {} failed: {}", job, e.getMessage());
        }
    }
}
