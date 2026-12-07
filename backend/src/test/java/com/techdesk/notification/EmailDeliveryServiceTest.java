package com.techdesk.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;
import java.util.Properties;

import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;

/** No e-mail is sent: the JavaMailSender is a Mockito mock. */
@ExtendWith(MockitoExtension.class)
class EmailDeliveryServiceTest {

    private static final String ALLOWED = "tester@example.edu";

    @Mock
    private EmailNotificationRepository repository;

    @Mock
    private ObjectProvider<JavaMailSender> mailSenderProvider;

    @Mock
    private JavaMailSender mailSender;

    @BeforeEach
    void saveReturnsEntity() {
        lenient().when(repository.save(any(EmailNotification.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    private EmailDeliveryService service(boolean enabled) {
        NotificationProperties properties = new NotificationProperties(enabled, "sender@example.edu", "TechDesk Notifications",
                List.of(ALLOWED, "demo@example.com"), "http://localhost:5173", 3, Duration.ZERO, null);
        return new EmailDeliveryService(repository, mailSenderProvider, properties);
    }

    private static EmailMessage message(String recipient) {
        return new EmailMessage(NotificationType.TEST, "test:1", recipient, null, null, null,
                new EmailContent("[TechDesk Test] Subject", "<p>Hi</p>", "Hi"));
    }

    private void smtpAvailable() {
        when(mailSenderProvider.getIfAvailable()).thenReturn(mailSender);
        when(mailSenderProvider.getObject()).thenReturn(mailSender);
        when(mailSender.createMimeMessage()).thenAnswer(invocation -> new MimeMessage(Session.getInstance(new Properties())));
    }

    @Test
    void deliveryDisabledByDefaultRecordsSkippedWithoutSending() {
        EmailNotification result = service(false).deliver(message(ALLOWED));

        assertThat(result.getStatus()).isEqualTo(EmailStatus.SKIPPED);
        assertThat(result.getLastError()).contains("disabled");
        verifyNoInteractions(mailSenderProvider);
    }

    @Test
    void syntheticAddressIsNeverEmailedEvenWhenAllowlisted() {
        EmailNotification result = service(true).deliver(message("demo@example.com"));

        assertThat(result.getStatus()).isEqualTo(EmailStatus.SKIPPED);
        verifyNoInteractions(mailSenderProvider);
    }

    @Test
    void recipientOutsideAllowlistIsSkipped() {
        EmailNotification result = service(true).deliver(message("someone@example.edu"));

        assertThat(result.getStatus()).isEqualTo(EmailStatus.SKIPPED);
        assertThat(result.getLastError()).contains("allowlist");
    }

    @Test
    void sameEventIsNotDeliveredTwice() {
        when(repository.existsByDedupKeyAndRecipientEmail("test:1", ALLOWED)).thenReturn(true);

        assertThat(service(true).deliver(message(" Tester@Example.edu "))).isNull();
        verify(repository, never()).save(any());
    }

    @Test
    void acceptedBySmtpServerIsRecordedAsAccepted() {
        smtpAvailable();

        EmailNotification result = service(true).deliver(message(ALLOWED));

        assertThat(result.getStatus()).isEqualTo(EmailStatus.ACCEPTED);
        assertThat(result.getSentAt()).isNotNull();
        assertThat(result.getAttempts()).isEqualTo(1);
        verify(mailSender).send(any(MimeMessage.class));
    }

    @Test
    void temporaryFailureIsRetried() {
        smtpAvailable();
        doThrow(new MailSendException("Connection timed out")).doNothing().when(mailSender).send(any(MimeMessage.class));

        EmailNotification result = service(true).deliver(message(ALLOWED));

        assertThat(result.getStatus()).isEqualTo(EmailStatus.ACCEPTED);
        assertThat(result.getAttempts()).isEqualTo(2);
    }

    @Test
    void retriesAreLimited() {
        smtpAvailable();
        doThrow(new MailSendException("Connection refused")).when(mailSender).send(any(MimeMessage.class));

        EmailNotification result = service(true).deliver(message(ALLOWED));

        assertThat(result.getStatus()).isEqualTo(EmailStatus.FAILED);
        assertThat(result.getAttempts()).isEqualTo(3);
        verify(mailSender, times(3)).send(any(MimeMessage.class));
    }

    @Test
    void authenticationFailureIsNotRetried() {
        smtpAvailable();
        doThrow(new MailAuthenticationException("535 Authentication failed")).when(mailSender).send(any(MimeMessage.class));

        EmailNotification result = service(true).deliver(message(ALLOWED));

        assertThat(result.getStatus()).isEqualTo(EmailStatus.FAILED);
        assertThat(result.getAttempts()).isEqualTo(1);
    }
}
