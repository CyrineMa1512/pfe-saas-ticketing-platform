package com.pfesaas.platform.subscription.api;

import com.pfesaas.platform.subscription.TenantSubscription;
import com.pfesaas.platform.subscription.TenantSubscriptionStatus;
import java.time.Instant;
import java.util.UUID;

public record TenantSubscriptionResponse(
        UUID id,
        UUID tenantId,
        UUID planId,
        TenantSubscriptionStatus status,
        Instant startAt,
        Instant endAt,
        Instant createdAt,
        Instant updatedAt) {

    public static TenantSubscriptionResponse from(TenantSubscription subscription) {
        return new TenantSubscriptionResponse(
                subscription.id(),
                subscription.tenantId(),
                subscription.planId(),
                subscription.status(),
                subscription.startAt(),
                subscription.endAt(),
                subscription.createdAt(),
                subscription.updatedAt());
    }
}
