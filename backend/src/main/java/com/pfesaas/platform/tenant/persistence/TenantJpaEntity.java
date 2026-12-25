package com.pfesaas.platform.tenant.persistence;

import com.pfesaas.platform.tenant.Tenant;
import com.pfesaas.platform.tenant.TenantStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "tenants")
public class TenantJpaEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "name", nullable = false, length = 160)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private TenantStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected TenantJpaEntity() {
    }

    public static TenantJpaEntity fromDomain(Tenant tenant) {
        TenantJpaEntity entity = new TenantJpaEntity();
        entity.id = tenant.id();
        entity.name = tenant.name();
        entity.status = tenant.status();
        entity.createdAt = tenant.createdAt();
        entity.updatedAt = tenant.updatedAt();
        return entity;
    }

    public Tenant toDomain() {
        return new Tenant(id, name, status, createdAt, updatedAt);
    }

    public void updateStatus(TenantStatus newStatus, Instant changedAt) {
        status = newStatus;
        updatedAt = changedAt;
    }
}
