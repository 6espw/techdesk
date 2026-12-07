package com.techdesk.notification;

import java.util.List;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import com.techdesk.ticket.TicketEvents;
import com.techdesk.user.UserEvents;

/**
 * Reacts to ticket and account events.
 *
 * <p>{@code @TransactionalEventListener} runs only AFTER the database transaction committed
 * (a rolled-back change sends nothing), and {@code @Async} moves the work to a background
 * thread, so the API response never waits for the SMTP server and a mail error never breaks
 * the ticket operation.
 */
@Component
public class NotificationEventListener {

    private static final Logger log = LoggerFactory.getLogger(NotificationEventListener.class);

    private final NotificationComposer composer;
    private final EmailDeliveryService deliveryService;
    private final InAppNotificationService inAppService;

    public NotificationEventListener(NotificationComposer composer, EmailDeliveryService deliveryService,
                                     InAppNotificationService inAppService) {
        this.composer = composer;
        this.deliveryService = deliveryService;
        this.inAppService = inAppService;
    }

    @Async
    @TransactionalEventListener
    public void on(TicketEvents.TicketCreated event) {
        handle(event, event.actorId(), () -> composer.ticketCreated(event));
    }

    @Async
    @TransactionalEventListener
    public void on(TicketEvents.TicketBecameCritical event) {
        handle(event, event.actorId(), () -> composer.ticketBecameCritical(event));
    }

    @Async
    @TransactionalEventListener
    public void on(TicketEvents.TicketAssigned event) {
        handle(event, event.actorId(), () -> composer.ticketAssigned(event));
    }

    @Async
    @TransactionalEventListener
    public void on(TicketEvents.TicketStatusChanged event) {
        handle(event, event.actorId(), () -> composer.statusChanged(event));
    }

    @Async
    @TransactionalEventListener
    public void on(TicketEvents.CommentAdded event) {
        handle(event, event.actorId(), () -> composer.commentAdded(event));
    }

    @Async
    @TransactionalEventListener
    public void on(UserEvents.AccountCreated event) {
        handle(event, null, () -> composer.accountCreated(event));
    }

    @Async
    @TransactionalEventListener
    public void on(UserEvents.PasswordReset event) {
        handle(event, null, () -> composer.passwordReset(event));
    }

    /**
     * The recipients are decided once; the in-app notifications and the e-mails are then stored and
     * sent independently, so a problem with one channel never affects the other.
     */
    private void handle(Object event, Long actorId, Supplier<List<EmailMessage>> compose) {
        List<EmailMessage> messages;
        try {
            messages = compose.get();
        } catch (RuntimeException e) {
            log.warn("Notifications for {} could not be prepared: {}", event.getClass().getSimpleName(), e.getMessage());
            return;
        }
        try {
            inAppService.record(messages, actorId);
        } catch (RuntimeException e) {
            log.warn("In-app notifications for {} could not be stored: {}", event.getClass().getSimpleName(), e.getMessage());
        }
        try {
            deliveryService.deliverAll(messages);
        } catch (RuntimeException e) {
            log.warn("E-mails for {} could not be processed: {}", event.getClass().getSimpleName(), e.getMessage());
        }
    }
}
