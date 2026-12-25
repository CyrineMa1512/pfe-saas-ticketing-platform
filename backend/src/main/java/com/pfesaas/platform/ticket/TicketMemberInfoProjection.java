package com.pfesaas.platform.ticket;

import java.util.UUID;

public record TicketMemberInfoProjection(
        UUID ticketId,
        UUID creatorMembershipId,
        String creatorDisplayName,
        String creatorEmail,
        UUID assignedMembershipId,
        String assignedDisplayName,
        String assignedEmail) {
}
