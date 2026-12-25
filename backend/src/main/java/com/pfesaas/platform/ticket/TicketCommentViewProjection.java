package com.pfesaas.platform.ticket;

import java.time.Instant;
import java.util.UUID;

public record TicketCommentViewProjection(
        UUID id,
        UUID tenantId,
        UUID ticketId,
        String content,
        TicketCommentVisibility visibility,
        Instant createdAt,
        Instant updatedAt,
        UUID authorMembershipId,
        String authorDisplayName,
        String authorEmail) {
}
