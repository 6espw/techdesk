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

/** One notification in a user's in-app inbox ({@code in_app_notifications}). */
@Entity
@Table(name = "in_app_notifications")
public class InAppNotification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long recipientId;

    @Enumerated(EnumType.STRING)
    @Column(name = "notification_type", nullable = false)
    private NotificationType type;

    @Column(nullable = false)
    private String title;

    private Long ticketId;

    @Column(nullable = false)
    private String dedupKey;

    private Instant readAt;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    protected InAppNotification() {
        // for JPA
    }

    public InAppNotification(Long recipientId, NotificationType type, String title, Long ticketId, String dedupKey) {
        this.recipientId = recipientId;
        this.type = type;
        this.title = title.length() > 255 ? title.substring(0, 254) + "…" : title;
        this.ticketId = ticketId;
        this.dedupKey = dedupKey;
    }

    public void markRead(Instant now) {
        if (readAt == null) {
            readAt = now;
        }
    }

    public Long getId() {
        return id;
    }

    public Long getRecipientId() {
        return recipientId;
    }

    public NotificationType getType() {
        return type;
    }

    public String getTitle() {
        return title;
    }

    public Long getTicketId() {
        return ticketId;
    }

    public String getDedupKey() {
        return dedupKey;
    }

    public Instant getReadAt() {
        return readAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
