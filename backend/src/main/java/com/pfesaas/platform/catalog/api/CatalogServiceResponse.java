package com.pfesaas.platform.catalog.api;

import com.pfesaas.platform.catalog.CatalogServiceItem;
import com.pfesaas.platform.catalog.CatalogServiceStatus;
import java.time.Instant;
import java.util.UUID;

public record CatalogServiceResponse(
        UUID id,
        String name,
        String description,
        CatalogServiceStatus status,
        Instant createdAt,
        Instant updatedAt) {

    public static CatalogServiceResponse from(CatalogServiceItem item) {
        return new CatalogServiceResponse(
                item.id(), item.name(), item.description(), item.status(), item.createdAt(), item.updatedAt());
    }
}
