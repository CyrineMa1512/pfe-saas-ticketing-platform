package com.pfesaas.platform.ticket;

import java.util.UUID;

public record TicketMemberInfo(UUID membershipId, String displayName, String email) {
}
