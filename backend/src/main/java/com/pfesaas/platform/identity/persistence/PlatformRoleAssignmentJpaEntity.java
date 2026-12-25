package com.pfesaas.platform.identity.persistence;

import com.pfesaas.platform.identity.PlatformRole;
import com.pfesaas.platform.identity.PlatformRoleAssignment;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "platform_role_assignments")
@IdClass(PlatformRoleAssignmentId.class)
public class PlatformRoleAssignmentJpaEntity {

    @Id
    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Id
    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 32)
    private PlatformRole role;

    @Column(name = "assigned_at", nullable = false)
    private Instant assignedAt;

    protected PlatformRoleAssignmentJpaEntity() {
    }

    public static PlatformRoleAssignmentJpaEntity fromDomain(PlatformRoleAssignment assignment) {
        PlatformRoleAssignmentJpaEntity entity = new PlatformRoleAssignmentJpaEntity();
        entity.userId = assignment.userId();
        entity.role = assignment.role();
        entity.assignedAt = assignment.assignedAt();
        return entity;
    }

    public PlatformRoleAssignment toDomain() {
        return new PlatformRoleAssignment(userId, role, assignedAt);
    }
}
