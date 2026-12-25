package com.pfesaas.platform.tenant;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public record Tenant(UUID id, String name, TenantStatus status, Instant createdAt, Instant updatedAt) {

    public Tenant {
        Objects.requireNonNull(id, "id is required");
        name = requiredText(name);
        Objects.requireNonNull(status, "status is required");
        Objects.requireNonNull(createdAt, "createdAt is required");
        Objects.requireNonNull(updatedAt, "updatedAt is required");
        if (updatedAt.isBefore(createdAt)) {
            throw new IllegalArgumentException("updatedAt cannot be before createdAt");
        }
    }

    private static String requiredText(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("name is required");
        }
        String normalized = name.strip();
        if (normalized.length() > 160) {
            throw new IllegalArgumentException("name cannot exceed 160 characters");
        }
        return normalized;
    }
}
