package com.pfesaas.platform.ticket;

import java.time.Instant;

public record TicketView(
        Ticket ticket,
        TicketMemberInfo creator,
        TicketMemberInfo assignedAgent,
        long commentCount,
        Instant lastActivityAt) {
}
