package com.pfesaas.platform.dashboard;

import com.pfesaas.platform.ticket.TicketStatus;
import java.util.List;
import java.util.Map;

public record UserDashboardResponse(
        long totalTickets,
        Map<TicketStatus, Long> ticketsByStatus,
        List<TicketSummaryResponse> recentlyUpdatedTickets) {
}
