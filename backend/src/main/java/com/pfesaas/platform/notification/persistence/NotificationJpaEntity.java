package com.pfesaas.platform.notification.persistence;

import com.pfesaas.platform.notification.InAppNotification;
import com.pfesaas.platform.notification.NotificationType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "notifications")
public class NotificationJpaEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "recipient_user_id", nullable = false, updatable = false)
    private UUID recipientUserId;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Enumerated(EnumType.STRING)
    @Column(name = "notification_type", nullable = false, length = 32, updatable = false)
    private NotificationType type;

    @Column(name = "title", nullable = false, length = 120, updatable = false)
    private String title;

    @Column(name = "message", nullable = false, length = 240, updatable = false)
    private String message;

    @Column(name = "related_ticket_id", updatable = false)
    private UUID relatedTicketId;

    @Column(name = "is_read", nullable = false)
    private boolean read;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected NotificationJpaEntity() {
    }

    public static NotificationJpaEntity fromDomain(InAppNotification notification) {
        NotificationJpaEntity entity = new NotificationJpaEntity();
        entity.id = notification.id();
        entity.recipientUserId = notification.recipientUserId();
        entity.tenantId = notification.tenantId();
        entity.type = notification.type();
        entity.title = notification.title();
        entity.message = notification.message();
        entity.relatedTicketId = notification.relatedTicketId();
        entity.read = notification.read();
        entity.createdAt = notification.createdAt();
        return entity;
    }

    public InAppNotification toDomain() {
        return new InAppNotification(
                id, recipientUserId, tenantId, type, title, message, relatedTicketId, read, createdAt);
    }

    public void markRead() {
        read = true;
    }
}
