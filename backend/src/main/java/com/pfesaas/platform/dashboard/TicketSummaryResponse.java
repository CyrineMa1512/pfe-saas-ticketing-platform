package com.pfesaas.platform.dashboard;

import com.pfesaas.platform.ticket.TicketPriority;
import com.pfesaas.platform.ticket.TicketStatus;
import com.pfesaas.platform.ticket.TicketSummaryProjection;
import java.time.Instant;
import java.util.UUID;

public record TicketSummaryResponse(
        UUID id, String title, TicketStatus status, TicketPriority priority, Instant updatedAt) {

    public static TicketSummaryResponse from(TicketSummaryProjection ticket) {
        return new TicketSummaryResponse(
                ticket.id(), ticket.title(), ticket.status(), ticket.priority(), ticket.updatedAt());
    }
}
