package com.pfesaas.platform.membership.persistence;

import com.pfesaas.platform.membership.Membership;
import com.pfesaas.platform.membership.MembershipRole;
import com.pfesaas.platform.membership.MembershipStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "memberships")
public class MembershipJpaEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 32)
    private MembershipRole role;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private MembershipStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected MembershipJpaEntity() {
    }

    public static MembershipJpaEntity fromDomain(Membership membership) {
        MembershipJpaEntity entity = new MembershipJpaEntity();
        entity.id = membership.id();
        entity.userId = membership.userId();
        entity.tenantId = membership.tenantId();
        entity.role = membership.role();
        entity.status = membership.status();
        entity.createdAt = membership.createdAt();
        entity.updatedAt = membership.updatedAt();
        return entity;
    }

    public Membership toDomain() {
        return new Membership(id, userId, tenantId, role, status, createdAt, updatedAt);
    }

    public void updateStatus(MembershipStatus newStatus, Instant changedAt) {
        status = newStatus;
        updatedAt = changedAt;
    }

    public void updateRole(MembershipRole newRole, Instant changedAt) {
        role = newRole;
        updatedAt = changedAt;
    }

    public UUID userId() {
        return userId;
    }

    public UUID tenantId() {
        return tenantId;
    }
}
