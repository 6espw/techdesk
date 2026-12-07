package com.techdesk.notification;

import java.time.Instant;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.techdesk.auth.AuthenticatedUser;
import com.techdesk.common.BusinessRuleException;
import com.techdesk.common.PageResponse;
import com.techdesk.common.SortValidator;
import com.techdesk.user.User;
import com.techdesk.user.UserRepository;

/** Notification history, settings overview and test e-mails (administrators only). */
@Service
public class NotificationAdminService {

    private static final Set<String> SORTABLE_PROPERTIES = Set.of("id", "createdAt", "status", "type");

    private final EmailNotificationRepository repository;
    private final EmailDeliveryService deliveryService;
    private final NotificationProperties properties;
    private final UserRepository userRepository;
    private final String smtpHost;
    private final int smtpPort;

    public NotificationAdminService(EmailNotificationRepository repository, EmailDeliveryService deliveryService,
                                    NotificationProperties properties, UserRepository userRepository,
                                    @Value("${spring.mail.host:}") String smtpHost,
                                    @Value("${spring.mail.port:587}") int smtpPort) {
        this.repository = repository;
        this.deliveryService = deliveryService;
        this.properties = properties;
        this.userRepository = userRepository;
        this.smtpHost = smtpHost;
        this.smtpPort = smtpPort;
    }

    @Transactional(readOnly = true)
    public PageResponse<EmailNotificationResponse> findHistory(EmailStatus status, Pageable pageable) {
        SortValidator.requireAllowed(pageable, SORTABLE_PROPERTIES);
        var page = status == null ? repository.findAll(pageable) : repository.findByStatus(status, pageable);
        return PageResponse.from(page.map(EmailNotificationResponse::from));
    }

    /** Current configuration without secrets (the SMTP user name and password are never returned). */
    public NotificationSettingsResponse getSettings() {
        return new NotificationSettingsResponse(
                properties.enabled(),
                StringUtils.hasText(smtpHost) ? smtpHost : null,
                smtpPort,
                StringUtils.hasText(properties.fromAddress()) ? properties.fromAddress() : null,
                properties.fromName(),
                properties.allowedRecipients(),
                properties.escalation().unassignedAfter().toHours(),
                properties.escalation().overdueAfter().toHours(),
                properties.escalation().warrantyDays());
    }

    /**
     * Sends a test e-mail immediately and returns its history entry. Only allowlisted recipients
     * are accepted, and only while delivery is enabled.
     */
    public EmailNotificationResponse sendTestEmail(String recipient, AuthenticatedUser admin) {
        String address = recipient.trim().toLowerCase(Locale.ROOT);
        if (!properties.enabled()) {
            throw new BusinessRuleException("E-mail delivery is disabled. Set TECHDESK_MAIL_ENABLED=true to send test e-mails.");
        }
        if (!deliveryService.isAllowlisted(address)) {
            throw new BusinessRuleException("Test e-mails can only be sent to allowlisted recipients.");
        }

        Long recipientUserId = userRepository.findByEmail(address).map(User::getId).orElse(null);
        EmailContent content = EmailTemplate.of("Test e-mail", "SMTP configuration works")
                .paragraph("This test e-mail was requested by " + admin.getFullName() + " from the TechDesk "
                        + "notification settings. If you can read it, the SMTP server accepted and delivered it.")
                .detail("Sent at", Instant.now().toString())
                .action("Open TechDesk", properties.appUrl() + "/notifications")
                .render("Test e-mail");
        EmailMessage message = new EmailMessage(NotificationType.TEST, "test:" + UUID.randomUUID(), address,
                recipientUserId, null, null, content);
        return EmailNotificationResponse.from(deliveryService.deliver(message));
    }
}
