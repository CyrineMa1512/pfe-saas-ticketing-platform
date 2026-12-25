package com.pfesaas.platform.notification;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public record InAppNotification(
        UUID id,
        UUID recipientUserId,
        UUID tenantId,
        NotificationType type,
        String title,
        String message,
        UUID relatedTicketId,
        boolean read,
        Instant createdAt) {

    public InAppNotification {
        Objects.requireNonNull(id, "id is required");
        Objects.requireNonNull(recipientUserId, "recipientUserId is required");
        Objects.requireNonNull(tenantId, "tenantId is required");
        Objects.requireNonNull(type, "type is required");
        title = requiredText(title, 120, "title");
        message = requiredText(message, 240, "message");
        Objects.requireNonNull(createdAt, "createdAt is required");
    }

    private static String requiredText(String value, int maxLength, String fieldName) {
        if (value == null || value.isBlank() || value.strip().length() > maxLength) {
            throw new IllegalArgumentException(fieldName + " must contain 1 to " + maxLength + " characters");
        }
        return value.strip();
    }
}
