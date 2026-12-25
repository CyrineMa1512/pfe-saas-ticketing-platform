package com.pfesaas.platform.identity;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public record PlatformRoleAssignment(UUID userId, PlatformRole role, Instant assignedAt) {

    public PlatformRoleAssignment {
        Objects.requireNonNull(userId, "userId is required");
        Objects.requireNonNull(role, "role is required");
        Objects.requireNonNull(assignedAt, "assignedAt is required");
    }
}
