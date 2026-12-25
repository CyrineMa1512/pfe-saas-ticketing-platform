package com.pfesaas.platform.ticket;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public record TicketComment(
        UUID id,
        UUID tenantId,
        UUID ticketId,
        UUID authorMembershipId,
        String content,
        TicketCommentVisibility visibility,
        Instant createdAt,
        Instant updatedAt) {

    public TicketComment {
        Objects.requireNonNull(id, "id is required");
        Objects.requireNonNull(tenantId, "tenantId is required");
        Objects.requireNonNull(ticketId, "ticketId is required");
        Objects.requireNonNull(authorMembershipId, "authorMembershipId is required");
        if (content == null || content.isBlank() || content.strip().length() > 5000) {
            throw new IllegalArgumentException("Comment content must contain 1 to 5000 characters");
        }
        content = content.strip();
        Objects.requireNonNull(visibility, "visibility is required");
        Objects.requireNonNull(createdAt, "createdAt is required");
        Objects.requireNonNull(updatedAt, "updatedAt is required");
        if (updatedAt.isBefore(createdAt)) {
            throw new IllegalArgumentException("Comment timestamps are inconsistent");
        }
    }
}
