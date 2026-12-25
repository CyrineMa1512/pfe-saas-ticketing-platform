package com.pfesaas.platform.membership;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public record Membership(
        UUID id,
        UUID userId,
        UUID tenantId,
        MembershipRole role,
        MembershipStatus status,
        Instant createdAt,
        Instant updatedAt) {

    public Membership {
        Objects.requireNonNull(id, "id is required");
        Objects.requireNonNull(userId, "userId is required");
        Objects.requireNonNull(tenantId, "tenantId is required");
        Objects.requireNonNull(role, "role is required");
        Objects.requireNonNull(status, "status is required");
        Objects.requireNonNull(createdAt, "createdAt is required");
        Objects.requireNonNull(updatedAt, "updatedAt is required");
        if (updatedAt.isBefore(createdAt)) {
            throw new IllegalArgumentException("updatedAt cannot be before createdAt");
        }
    }
}
