package com.pfesaas.platform.ticket;

import java.time.Instant;
import java.util.UUID;

public record TicketCommentActivityProjection(UUID ticketId, long commentCount, Instant latestCommentAt) {
}
