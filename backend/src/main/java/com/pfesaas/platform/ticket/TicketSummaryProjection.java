package com.pfesaas.platform.ticket;

import java.time.Instant;
import java.util.UUID;

public record TicketSummaryProjection(
        UUID id, String title, TicketStatus status, TicketPriority priority, Instant updatedAt) {
}
