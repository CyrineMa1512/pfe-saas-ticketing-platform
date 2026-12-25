package com.pfesaas.platform.catalog;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public record CatalogServiceItem(
        UUID id,
        String name,
        String description,
        CatalogServiceStatus status,
        Instant createdAt,
        Instant updatedAt) {

    public CatalogServiceItem {
        Objects.requireNonNull(id, "id is required");
        name = requiredText(name, 120, "name");
        description = requiredText(description, 2000, "description");
        Objects.requireNonNull(status, "status is required");
        Objects.requireNonNull(createdAt, "createdAt is required");
        Objects.requireNonNull(updatedAt, "updatedAt is required");
        if (updatedAt.isBefore(createdAt)) {
            throw new IllegalArgumentException("updatedAt cannot be before createdAt");
        }
    }

    public CatalogServiceItem withDetails(String newName, String newDescription, Instant changedAt) {
        return new CatalogServiceItem(id, newName, newDescription, status, createdAt, changedAt);
    }

    public CatalogServiceItem withStatus(CatalogServiceStatus newStatus, Instant changedAt) {
        return new CatalogServiceItem(id, name, description, newStatus, createdAt, changedAt);
    }

    private static String requiredText(String value, int maximumLength, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(fieldName + " is required");
        }
        String normalized = value.strip();
        if (normalized.length() > maximumLength) {
            throw new IllegalArgumentException(fieldName + " cannot exceed " + maximumLength + " characters");
        }
        return normalized;
    }
}
