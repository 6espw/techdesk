package com.techdesk.notification;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Scheduled in-app escalations do not depend on SMTP; scheduled e-mails have their own switch. */
@ExtendWith(MockitoExtension.class)
class NotificationSchedulerTest {

    @Mock
    private NotificationComposer composer;

    @Mock
    private EmailDeliveryService deliveryService;

    @Mock
    private InAppNotificationService inAppService;

    private NotificationScheduler scheduler(boolean mailEnabled, boolean inApp, boolean scheduledEmail) {
        NotificationProperties properties = new NotificationProperties(mailEnabled, "sender@example.edu", "TechDesk",
                List.of(), "http://localhost:5173", 3, Duration.ZERO,
                new NotificationProperties.Escalation(Duration.ofHours(4), Duration.ofHours(72), 30,
                        Duration.ofHours(24), inApp, scheduledEmail));
        return new NotificationScheduler(composer, deliveryService, inAppService, properties);
    }

    @Test
    void inAppEscalationsRunWhileEmailDeliveryIsDisabled() {
        List<EmailMessage> messages = List.of();
        when(composer.ticketEscalations(any())).thenReturn(messages);

        scheduler(false, true, true).escalateTickets();

        verify(inAppService).record(messages, null);
        verifyNoInteractions(deliveryService);
    }

    @Test
    void scheduledEmailsCanBeSwitchedOffSeparately() {
        when(composer.ticketEscalations(any())).thenReturn(List.of());

        scheduler(true, true, false).escalateTickets();
        scheduler(true, true, false).warnAboutWarranties();

        verifyNoInteractions(deliveryService);
    }

    @Test
    void bothChannelsWhenEverythingIsEnabled() {
        List<EmailMessage> messages = List.of();
        when(composer.ticketEscalations(any())).thenReturn(messages);

        scheduler(true, true, true).escalateTickets();

        verify(inAppService).record(messages, null);
        verify(deliveryService).deliverAll(messages);
    }

    @Test
    void nothingRunsWhenBothChannelsAreOff() {
        scheduler(false, false, true).escalateTickets();

        verifyNoInteractions(composer, inAppService, deliveryService);
    }
}
