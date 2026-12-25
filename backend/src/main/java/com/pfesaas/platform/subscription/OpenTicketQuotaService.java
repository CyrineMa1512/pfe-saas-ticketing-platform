package com.pfesaas.platform.subscription;

import java.util.Objects;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OpenTicketQuotaService {

    private final SubscriptionQuotaService subscriptionQuotaService;
    private final ObjectProvider<OpenTicketCountProvider> countProvider;

    public OpenTicketQuotaService(
            SubscriptionQuotaService subscriptionQuotaService,
            ObjectProvider<OpenTicketCountProvider> countProvider) {
        this.subscriptionQuotaService = subscriptionQuotaService;
        this.countProvider = countProvider;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void requireAvailableOpenTicketCapacity(UUID tenantId) {
        requireCapacity(tenantId);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void requireOpenTicketCapacityForReopening(UUID tenantId) {
        requireCapacity(tenantId);
    }

    private void requireCapacity(UUID tenantId) {
        Objects.requireNonNull(tenantId, "tenantId is required");
        SubscriptionQuotaLimits limits = subscriptionQuotaService.requireCurrentQuotaLimits(tenantId);
        OpenTicketCountProvider provider = countProvider.getIfAvailable();
        if (provider == null) {
            throw new OpenTicketQuotaProviderUnavailableException();
        }
        long openTickets = provider.countOpenTickets(tenantId);
        if (openTickets < 0) {
            throw new IllegalStateException("Ticket count provider returned a negative count");
        }
        if (openTickets >= limits.maxOpenTickets()) {
            throw new OpenTicketQuotaExceededException();
        }
    }
}
