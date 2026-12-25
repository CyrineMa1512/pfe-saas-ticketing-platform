package com.pfesaas.platform.ticket.persistence;

import com.pfesaas.platform.subscription.OpenTicketCountProvider;
import com.pfesaas.platform.ticket.TicketStatus;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class JpaOpenTicketCountProvider implements OpenTicketCountProvider {

    private static final List<TicketStatus> CAPACITY_CONSUMING_STATUSES =
            List.of(TicketStatus.OPEN, TicketStatus.IN_PROGRESS);

    private final TicketRepository ticketRepository;

    public JpaOpenTicketCountProvider(TicketRepository ticketRepository) {
        this.ticketRepository = ticketRepository;
    }

    @Override
    public long countOpenTickets(UUID tenantId) {
        return ticketRepository.countByTenantIdAndStatusIn(tenantId, CAPACITY_CONSUMING_STATUSES);
    }
}
