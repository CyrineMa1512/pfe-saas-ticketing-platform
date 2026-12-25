package com.pfesaas.platform.subscription;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public record TenantSubscription(
        UUID id,
        UUID tenantId,
        UUID planId,
        TenantSubscriptionStatus status,
        Instant startAt,
        Instant endAt,
        Instant createdAt,
        Instant updatedAt) {

    public TenantSubscription {
        Objects.requireNonNull(id, "id is required");
        Objects.requireNonNull(tenantId, "tenantId is required");
        Objects.requireNonNull(planId, "planId is required");
        Objects.requireNonNull(status, "status is required");
        Objects.requireNonNull(startAt, "startAt is required");
        Objects.requireNonNull(createdAt, "createdAt is required");
        Objects.requireNonNull(updatedAt, "updatedAt is required");
        if (endAt != null && !endAt.isAfter(startAt)) {
            throw new IllegalArgumentException("endAt must be after startAt");
        }
        if (updatedAt.isBefore(createdAt)) {
            throw new IllegalArgumentException("updatedAt cannot be before createdAt");
        }
    }

    public TenantSubscription close(
            TenantSubscriptionStatus newStatus, Instant endedAt, Instant changedAt) {
        return new TenantSubscription(
                id, tenantId, planId, newStatus, startAt, endedAt, createdAt, changedAt);
    }
}
