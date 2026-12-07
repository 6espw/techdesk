package com.techdesk.notification;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.CreationTimestamp;

/**
 * One row of the e-mail history ({@code email_notifications}). The message body is not stored.
 * Ticket, asset and user are kept as plain IDs: the history must survive their deletion.
 */
@Entity
@Table(name = "email_notifications")
public class EmailNotification {

    private static final int MAX_ERROR_LENGTH = 500;
    private static final int MAX_SUBJECT_LENGTH = 255;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "notification_type", nullable = false)
    private NotificationType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EmailStatus status = EmailStatus.PENDING;

    @Column(nullable = false)
    private String recipientEmail;

    private Long recipientUserId;

    @Column(nullable = false)
    private String subject;

    @Column(nullable = false)
    private String dedupKey;

    private Long ticketId;
    private Long assetId;

    @Column(nullable = false)
    private int attempts;

    private String lastError;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    private Instant sentAt;

    protected EmailNotification() {
        // for JPA
    }

    public EmailNotification(EmailMessage message) {
        this.type = message.type();
        this.recipientEmail = message.recipientEmail();
        this.recipientUserId = message.recipientUserId();
        this.subject = truncate(message.content().subject(), MAX_SUBJECT_LENGTH);
        this.dedupKey = message.dedupKey();
        this.ticketId = message.ticketId();
        this.assetId = message.assetId();
    }

    public void recordAttempt() {
        attempts++;
    }

    public void markAccepted(Instant acceptedAt) {
        status = EmailStatus.ACCEPTED;
        sentAt = acceptedAt;
        lastError = null;
    }

    public void markFailed(String reason) {
        status = EmailStatus.FAILED;
        lastError = truncate(reason, MAX_ERROR_LENGTH);
    }

    public void markSkipped(String reason) {
        status = EmailStatus.SKIPPED;
        lastError = truncate(reason, MAX_ERROR_LENGTH);
    }

    private static String truncate(String text, int maxLength) {
        if (text == null || text.length() <= maxLength) {
            return text;
        }
        return text.substring(0, maxLength - 1) + "…";
    }

    public Long getId() {
        return id;
    }

    public NotificationType getType() {
        return type;
    }

    public EmailStatus getStatus() {
        return status;
    }

    public String getRecipientEmail() {
        return recipientEmail;
    }

    public Long getRecipientUserId() {
        return recipientUserId;
    }

    public String getSubject() {
        return subject;
    }

    public String getDedupKey() {
        return dedupKey;
    }

    public Long getTicketId() {
        return ticketId;
    }

    public Long getAssetId() {
        return assetId;
    }

    public int getAttempts() {
        return attempts;
    }

    public String getLastError() {
        return lastError;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getSentAt() {
        return sentAt;
    }
}
