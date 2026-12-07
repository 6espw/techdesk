package com.techdesk.notification;

import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.techdesk.ticket.TicketEvents;

/** In-app notifications do not depend on e-mail delivery (no e-mail is sent: all mocks). */
@ExtendWith(MockitoExtension.class)
class NotificationEventListenerTest {

    @Mock
    private NotificationComposer composer;

    @Mock
    private EmailDeliveryService deliveryService;

    @Mock
    private InAppNotificationService inAppService;

    @InjectMocks
    private NotificationEventListener listener;

    @Test
    void inAppNotificationsAreStoredEvenIfEmailFails() {
        TicketEvents.CommentAdded event = new TicketEvents.CommentAdded(10L, 50L, false, 2L);
        List<EmailMessage> messages = List.of();
        when(composer.commentAdded(event)).thenReturn(messages);
        doThrow(new IllegalStateException("SMTP down")).when(deliveryService).deliverAll(anyList());

        listener.on(event);

        verify(inAppService).record(messages, 2L);
    }
}
