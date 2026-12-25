package com.pfesaas.platform.notification.api;

import com.pfesaas.platform.notification.InAppNotification;
import com.pfesaas.platform.notification.NotificationType;
import java.time.Instant;
import java.util.UUID;

public record NotificationResponse(
        UUID id,
        NotificationType type,
        String title,
        String message,
        UUID relatedTicketId,
        boolean read,
        Instant createdAt) {

    public static NotificationResponse from(InAppNotification notification) {
        return new NotificationResponse(
                notification.id(),
                notification.type(),
                notification.title(),
                notification.message(),
                notification.relatedTicketId(),
                notification.read(),
                notification.createdAt());
    }
}
