package com.pfesaas.platform.dashboard;

import com.pfesaas.platform.audit.api.AuditEventResponse;
import com.pfesaas.platform.ticket.TicketStatus;
import java.util.List;
import java.util.Map;

public record AgentDashboardResponse(
        long assignedTickets,
        long unassignedTickets,
        Map<TicketStatus, Long> ticketsByStatus,
        List<TicketSummaryResponse> recentlyUpdatedTickets,
        List<AuditEventResponse> recentActivity) {
}
