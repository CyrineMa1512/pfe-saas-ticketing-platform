package com.pfesaas.platform.dashboard;

import com.pfesaas.platform.subscription.DashboardSubscriptionProjection;
import com.pfesaas.platform.subscription.TenantSubscriptionStatus;
import java.time.Instant;
import java.util.UUID;

public record DashboardSubscriptionResponse(
        UUID subscriptionId,
        UUID planId,
        String planName,
        TenantSubscriptionStatus status,
        Instant startAt,
        Instant endAt,
        int maxOpenTickets) {

    public static DashboardSubscriptionResponse from(DashboardSubscriptionProjection subscription) {
        if (subscription == null
                || subscription.endAt() != null && !subscription.endAt().isAfter(Instant.now())) {
            return null;
        }
        return new DashboardSubscriptionResponse(
                subscription.id(),
                subscription.planId(),
                subscription.planName(),
                subscription.status(),
                subscription.startAt(),
                subscription.endAt(),
                subscription.maxOpenTickets());
    }
}
