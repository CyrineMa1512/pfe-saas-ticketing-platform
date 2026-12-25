package com.pfesaas.platform.ticket;

import com.pfesaas.platform.membership.MembershipRole;
import java.util.UUID;

public record TicketActorContext(UUID tenantId, UUID userId, UUID membershipId, MembershipRole role) {
}
