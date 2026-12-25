package com.pfesaas.platform.subscription;

import java.time.Instant;
import java.util.UUID;

public record DashboardSubscriptionProjection(
        UUID id,
        UUID planId,
        String planName,
        TenantSubscriptionStatus status,
        Instant startAt,
        Instant endAt,
        int maxOpenTickets) {
}
