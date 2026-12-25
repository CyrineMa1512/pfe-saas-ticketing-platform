package com.pfesaas.platform.ticket.api;

import com.pfesaas.platform.ticket.TicketMemberInfo;
import java.util.UUID;

public record TicketMemberSummaryResponse(UUID membershipId, String displayName, String email) {

    public static TicketMemberSummaryResponse from(TicketMemberInfo member) {
        return member == null
                ? null
                : new TicketMemberSummaryResponse(member.membershipId(), member.displayName(), member.email());
    }
}
