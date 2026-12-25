package com.pfesaas.platform.tenant.api;

import com.pfesaas.platform.tenant.Tenant;
import com.pfesaas.platform.tenant.TenantStatus;
import java.time.Instant;
import java.util.UUID;

public record TenantResponse(
        UUID id, String name, TenantStatus status, Instant createdAt, Instant updatedAt) {

    public static TenantResponse from(Tenant tenant) {
        return new TenantResponse(
                tenant.id(), tenant.name(), tenant.status(), tenant.createdAt(), tenant.updatedAt());
    }
}
