package com.pfesaas.platform.dashboard;

import com.pfesaas.platform.audit.api.AuditEventResponse;
import com.pfesaas.platform.ticket.TicketPriority;
import com.pfesaas.platform.ticket.TicketStatus;
import java.util.List;
import java.util.Map;

public record TenantAdminDashboardResponse(
        long totalActiveMembers,
        Map<TicketStatus, Long> ticketsByStatus,
        Map<TicketPriority, Long> ticketsByPriority,
        long totalOpenTickets,
        long openTicketQuotaUsed,
        int openTicketQuotaMax,
        DashboardSubscriptionResponse activeSubscription,
        List<AuditEventResponse> recentActivity) {
}
