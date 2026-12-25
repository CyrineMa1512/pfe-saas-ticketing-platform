package com.pfesaas.platform.subscription.persistence;

import com.pfesaas.platform.subscription.TenantSubscription;
import com.pfesaas.platform.subscription.TenantSubscriptionStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "tenant_subscriptions")
public class TenantSubscriptionJpaEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "plan_id", nullable = false, updatable = false)
    private UUID planId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private TenantSubscriptionStatus status;

    @Column(name = "start_at", nullable = false, updatable = false)
    private Instant startAt;

    @Column(name = "end_at")
    private Instant endAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected TenantSubscriptionJpaEntity() {
    }

    public static TenantSubscriptionJpaEntity fromDomain(TenantSubscription subscription) {
        TenantSubscriptionJpaEntity entity = new TenantSubscriptionJpaEntity();
        entity.id = subscription.id();
        entity.tenantId = subscription.tenantId();
        entity.planId = subscription.planId();
        entity.status = subscription.status();
        entity.startAt = subscription.startAt();
        entity.endAt = subscription.endAt();
        entity.createdAt = subscription.createdAt();
        entity.updatedAt = subscription.updatedAt();
        return entity;
    }

    public TenantSubscription toDomain() {
        return new TenantSubscription(id, tenantId, planId, status, startAt, endAt, createdAt, updatedAt);
    }

    public UUID getPlanId() {
        return planId;
    }

    public TenantSubscriptionStatus getStatus() {
        return status;
    }

    public Instant getEndAt() {
        return endAt;
    }

    public void close(TenantSubscriptionStatus newStatus, Instant endedAt, Instant changedAt) {
        status = newStatus;
        endAt = endedAt;
        updatedAt = changedAt;
    }
}
