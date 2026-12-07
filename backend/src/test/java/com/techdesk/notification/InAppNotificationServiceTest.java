package com.techdesk.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import com.techdesk.common.ResourceNotFoundException;

@ExtendWith(MockitoExtension.class)
class InAppNotificationServiceTest {

    @Mock
    private InAppNotificationRepository repository;

    @InjectMocks
    private InAppNotificationService service;

    private static EmailMessage message(Long recipientId, Long ticketId, NotificationType type) {
        return new EmailMessage(type, "ticket-status:10:v2", "user" + recipientId + "@example.com", recipientId, ticketId, null,
                new EmailContent("[TechDesk Test] Ticket #10 resolved: Printer", "<p></p>", ""));
    }

    @Test
    void storesTicketNotificationsWithoutTestPrefix() {
        service.record(List.of(message(1L, 10L, NotificationType.TICKET_RESOLVED)), 4L);

        ArgumentCaptor<InAppNotification> saved = ArgumentCaptor.forClass(InAppNotification.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getRecipientId()).isEqualTo(1L);
        assertThat(saved.getValue().getTitle()).isEqualTo("Ticket #10 resolved: Printer");
        assertThat(saved.getValue().getTicketId()).isEqualTo(10L);
    }

    @Test
    void actorIsNotNotifiedAboutOwnAction() {
        service.record(List.of(message(4L, 10L, NotificationType.TICKET_CREATED)), 4L);

        verify(repository, never()).save(any());
    }

    @Test
    void accountMessagesAndDuplicatesAreSkipped() {
        when(repository.existsByRecipientIdAndDedupKey(1L, "ticket-status:10:v2")).thenReturn(true);

        service.record(List.of(message(2L, null, NotificationType.ACCOUNT_CREATED), message(1L, 10L, NotificationType.TICKET_RESOLVED)), 4L);

        verify(repository, never()).save(any());
    }

    @Test
    void usersCannotMarkSomeoneElsesNotification() {
        when(repository.findByIdAndRecipientId(7L, 2L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.markRead(7L, 2L)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void listIsAlwaysScopedToTheCurrentUser() {
        PageRequest page = PageRequest.of(0, 20);
        when(repository.findByRecipientIdAndReadAtIsNull(2L, page)).thenReturn(new PageImpl<>(List.of()));

        assertThat(service.findMine(2L, true, page).content()).isEmpty();
        verify(repository, never()).findAll(any(org.springframework.data.domain.Pageable.class));
    }

    @Test
    void markReadSetsTimestamp() {
        InAppNotification notification = new InAppNotification(2L, NotificationType.PUBLIC_COMMENT, "New comment", 10L, "comment:1");
        when(repository.findByIdAndRecipientId(7L, 2L)).thenReturn(Optional.of(notification));

        assertThat(service.markRead(7L, 2L).read()).isTrue();
    }
}
