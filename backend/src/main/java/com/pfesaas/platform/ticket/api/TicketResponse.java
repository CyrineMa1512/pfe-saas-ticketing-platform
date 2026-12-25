package com.pfesaas.platform.ticket.api;

import com.pfesaas.platform.ticket.Ticket;
import com.pfesaas.platform.ticket.TicketPriority;
import com.pfesaas.platform.ticket.TicketStatus;
import com.pfesaas.platform.ticket.TicketView;
import java.time.Instant;
import java.util.UUID;

public record TicketResponse(
        UUID id,
        String title,
        String description,
        String category,
        TicketPriority priority,
        TicketStatus status,
        Instant createdAt,
        Instant updatedAt,
        Instant resolvedAt,
        Instant closedAt,
        Instant assignedAt,
        Instant lastActivityAt,
        long commentCount,
        TicketMemberSummaryResponse creator,
        TicketMemberSummaryResponse assignedAgent) {

    public static TicketResponse from(TicketView view) {
        Ticket ticket = view.ticket();
        return new TicketResponse(
                ticket.id(),
                ticket.title(),
                ticket.description(),
                ticket.category(),
                ticket.priority(),
                ticket.status(),
                ticket.createdAt(),
                ticket.updatedAt(),
                ticket.resolvedAt(),
                ticket.closedAt(),
                ticket.assignedAt(),
                view.lastActivityAt(),
                view.commentCount(),
                TicketMemberSummaryResponse.from(view.creator()),
                TicketMemberSummaryResponse.from(view.assignedAgent()));
    }
}
