package com.techdesk.notification;

import java.io.UnsupportedEncodingException;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailException;
import org.springframework.mail.MailParseException;
import org.springframework.mail.MailPreparationException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/**
 * Sends e-mails and records each one in the history.
 *
 * <p>Safety rules, checked for every message:
 * <ul>
 *   <li>nothing is sent unless {@code techdesk.mail.enabled=true};</li>
 *   <li>synthetic addresses (example.com, .test, ...) are never e-mailed;</li>
 *   <li>only addresses on the allowlist receive e-mail;</li>
 *   <li>the same event is never e-mailed twice to the same recipient.</li>
 * </ul>
 * Temporary SMTP errors are retried a limited number of times. Errors are recorded, never thrown,
 * so a mail problem cannot break the operation that triggered the notification.
 */
@Service
public class EmailDeliveryService {

    private static final Logger log = LoggerFactory.getLogger(EmailDeliveryService.class);

    private static final Set<String> SYNTHETIC_DOMAINS = Set.of("example.com", "example.org", "example.net");
    private static final List<String> SYNTHETIC_SUFFIXES = List.of(".example", ".test", ".invalid", ".localhost");

    private final EmailNotificationRepository repository;
    private final ObjectProvider<JavaMailSender> mailSender;
    private final NotificationProperties properties;

    public EmailDeliveryService(EmailNotificationRepository repository, ObjectProvider<JavaMailSender> mailSender,
                                NotificationProperties properties) {
        this.repository = repository;
        this.mailSender = mailSender;
        this.properties = properties;
    }

    /** Delivers several messages; one failing message does not stop the others. */
    public void deliverAll(List<EmailMessage> messages) {
        for (EmailMessage message : messages) {
            try {
                deliver(message);
            } catch (RuntimeException e) {
                log.warn("E-mail notification {} could not be processed: {}", message.dedupKey(), e.getMessage());
            }
        }
    }

    /**
     * Records and (if allowed) sends one message.
     *
     * @return the history entry, or {@code null} if this event was already handled for the recipient
     */
    public EmailNotification deliver(EmailMessage message) {
        String recipient = normalize(message.recipientEmail());
        EmailMessage normalized = new EmailMessage(message.type(), message.dedupKey(), recipient,
                message.recipientUserId(), message.ticketId(), message.assetId(), message.content());
        if (repository.existsByDedupKeyAndRecipientEmail(message.dedupKey(), recipient)) {
            return null;
        }

        EmailNotification notification;
        try {
            notification = repository.save(new EmailNotification(normalized));
        } catch (DataIntegrityViolationException e) {
            return null; // the same event was recorded concurrently
        }

        String blockedReason = blockedReason(recipient);
        if (blockedReason != null) {
            notification.markSkipped(blockedReason);
            return repository.save(notification);
        }

        send(normalized, notification);
        return repository.save(notification);
    }

    public boolean isAllowlisted(String email) {
        String recipient = normalize(email);
        return !isSynthetic(recipient) && properties.allowedRecipients().contains(recipient);
    }

    /** Synthetic demo addresses are never e-mailed, even if someone adds them to the allowlist. */
    static boolean isSynthetic(String email) {
        String domain = email.substring(email.lastIndexOf('@') + 1);
        return SYNTHETIC_DOMAINS.contains(domain) || SYNTHETIC_SUFFIXES.stream().anyMatch(domain::endsWith);
    }

    private String blockedReason(String recipient) {
        if (!properties.enabled()) {
            return "E-mail delivery is disabled";
        }
        if (isSynthetic(recipient)) {
            return "Synthetic demo address; never e-mailed";
        }
        if (!properties.allowedRecipients().contains(recipient)) {
            return "Recipient is not on the allowlist";
        }
        if (!StringUtils.hasText(properties.fromAddress()) || mailSender.getIfAvailable() == null) {
            return "SMTP sender is not configured";
        }
        return null;
    }

    private void send(EmailMessage message, EmailNotification notification) {
        for (int attempt = 1; ; attempt++) {
            notification.recordAttempt();
            try {
                sendOnce(message);
                notification.markAccepted(Instant.now());
                return;
            } catch (MailAuthenticationException | MailParseException | MailPreparationException e) {
                // Wrong credentials or an invalid message: retrying cannot help.
                notification.markFailed(describe(e));
                log.warn("E-mail {} failed permanently: {}", notification.getDedupKey(), describe(e));
                return;
            } catch (MailException e) {
                // Connection problems, timeouts, temporary rejections: retry a limited number of times.
                if (attempt >= properties.maxAttempts()) {
                    notification.markFailed(describe(e));
                    log.warn("E-mail {} failed after {} attempts: {}", notification.getDedupKey(), attempt, describe(e));
                    return;
                }
                if (!pause()) {
                    notification.markFailed("Interrupted before retry: " + describe(e));
                    return;
                }
            }
        }
    }

    private void sendOnce(EmailMessage message) {
        JavaMailSender sender = mailSender.getObject();
        MimeMessage mime = sender.createMimeMessage();
        try {
            MimeMessageHelper helper = new MimeMessageHelper(mime, true, "UTF-8");
            helper.setFrom(properties.fromAddress(), properties.fromName());
            helper.setTo(message.recipientEmail());
            helper.setSubject(message.content().subject());
            helper.setText(message.content().text(), message.content().html());
            // Marks the message as automatic, so mail servers do not send out-of-office replies.
            mime.setHeader("Auto-Submitted", "auto-generated");
        } catch (MessagingException | UnsupportedEncodingException e) {
            throw new MailPreparationException("Could not build e-mail", e);
        }
        sender.send(mime);
    }

    private boolean pause() {
        try {
            Thread.sleep(properties.retryDelay().toMillis());
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    /** Short error text for the history; it never contains the SMTP password. */
    private static String describe(MailException e) {
        Throwable root = e.getMostSpecificCause();
        String text = root.getMessage() == null ? root.getClass().getSimpleName() : root.getMessage();
        return e.getClass().getSimpleName() + ": " + text.strip();
    }

    private static String normalize(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }
}
