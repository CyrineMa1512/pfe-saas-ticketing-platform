package com.pfesaas.platform.subscription;

import java.util.UUID;

@FunctionalInterface
public interface OpenTicketCountProvider {

    /**
     * Counts only tickets that consume open-ticket capacity for the tenant.
     */
    long countOpenTickets(UUID tenantId);
}
