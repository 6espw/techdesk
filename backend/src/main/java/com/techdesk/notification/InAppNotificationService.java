package com.techdesk.notification;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.techdesk.common.PageResponse;
import com.techdesk.common.ResourceNotFoundException;
import com.techdesk.common.SortValidator;

/**
 * In-app notifications (the bell icon). They are created from the same recipient decisions as
 * e-mails ({@link NotificationComposer}: inactive users, internal-note visibility, the actor),
 * but stored independently of SMTP, so they also work while e-mail delivery is disabled.
 */
@Service
public class InAppNotificationService {

    private static final Logger log = LoggerFactory.getLogger(InAppNotificationService.class);
    private static final Set<String> SORTABLE_PROPERTIES = Set.of("createdAt", "id");

    private final InAppNotificationRepository repository;

    public InAppNotificationService(InAppNotificationRepository repository) {
        this.repository = repository;
    }

    /**
     * Stores a notification for every ticket-related message, except for the person who caused the
     * event. Already stored events are skipped (duplicate prevention).
     */
    public void record(List<EmailMessage> messages, Long actorId) {
        for (EmailMessage message : messages) {
            if (message.ticketId() == null || message.recipientUserId() == null
                    || Objects.equals(message.recipientUserId(), actorId)
                    || repository.existsByRecipientIdAndDedupKey(message.recipientUserId(), message.dedupKey())) {
                continue;
            }
            try {
                repository.save(new InAppNotification(message.recipientUserId(), message.type(),
                        stripPrefix(message.content().subject()), message.ticketId(), message.dedupKey()));
            } catch (DataIntegrityViolationException e) {
                log.debug("In-app notification {} already exists", message.dedupKey());
            }
        }
    }

    @Transactional(readOnly = true)
    public PageResponse<InAppNotificationResponse> findMine(Long userId, boolean unreadOnly, Pageable pageable) {
        SortValidator.requireAllowed(pageable, SORTABLE_PROPERTIES);
        var page = unreadOnly
                ? repository.findByRecipientIdAndReadAtIsNull(userId, pageable)
                : repository.findByRecipientId(userId, pageable);
        return PageResponse.from(page.map(InAppNotificationResponse::from));
    }

    @Transactional(readOnly = true)
    public long countUnread(Long userId) {
        return repository.countByRecipientIdAndReadAtIsNull(userId);
    }

    /** Another user's notification answers 404, exactly like a missing one. */
    @Transactional
    public InAppNotificationResponse markRead(Long id, Long userId) {
        InAppNotification notification = repository.findByIdAndRecipientId(id, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification", id));
        notification.markRead(Instant.now());
        return InAppNotificationResponse.from(notification);
    }

    @Transactional
    public int markAllRead(Long userId) {
        return repository.markAllRead(userId, Instant.now());
    }

    private static String stripPrefix(String subject) {
        return subject.startsWith(EmailTemplate.SUBJECT_PREFIX)
                ? subject.substring(EmailTemplate.SUBJECT_PREFIX.length())
                : subject;
    }
}
