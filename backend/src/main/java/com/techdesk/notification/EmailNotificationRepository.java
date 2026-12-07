package com.techdesk.notification;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EmailNotificationRepository extends JpaRepository<EmailNotification, Long> {

    boolean existsByDedupKeyAndRecipientEmail(String dedupKey, String recipientEmail);

    Page<EmailNotification> findByStatus(EmailStatus status, Pageable pageable);
}
