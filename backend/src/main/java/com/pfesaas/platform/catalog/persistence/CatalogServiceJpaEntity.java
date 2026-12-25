package com.pfesaas.platform.catalog.persistence;

import com.pfesaas.platform.catalog.CatalogServiceItem;
import com.pfesaas.platform.catalog.CatalogServiceStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "catalog_services")
public class CatalogServiceJpaEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Column(name = "description", nullable = false, length = 2000)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private CatalogServiceStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected CatalogServiceJpaEntity() {
    }

    public static CatalogServiceJpaEntity fromDomain(CatalogServiceItem item) {
        CatalogServiceJpaEntity entity = new CatalogServiceJpaEntity();
        entity.id = item.id();
        entity.name = item.name();
        entity.description = item.description();
        entity.status = item.status();
        entity.createdAt = item.createdAt();
        entity.updatedAt = item.updatedAt();
        return entity;
    }

    public CatalogServiceItem toDomain() {
        return new CatalogServiceItem(id, name, description, status, createdAt, updatedAt);
    }

    public UUID getId() {
        return id;
    }

    public CatalogServiceStatus getStatus() {
        return status;
    }

    public void update(CatalogServiceItem item) {
        name = item.name();
        description = item.description();
        status = item.status();
        updatedAt = item.updatedAt();
    }
}
