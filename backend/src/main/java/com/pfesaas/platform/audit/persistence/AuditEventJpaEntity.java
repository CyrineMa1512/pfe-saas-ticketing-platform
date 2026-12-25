package com.pfesaas.platform.audit.persistence;

import com.pfesaas.platform.audit.AuditAction;
import com.pfesaas.platform.audit.AuditEvent;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "audit_events")
public class AuditEventJpaEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "actor_user_id", nullable = false, updatable = false)
    private UUID actorUserId;

    @Column(name = "tenant_id", updatable = false)
    private UUID tenantId;

    @Enumerated(EnumType.STRING)
    @Column(name = "action_type", nullable = false, length = 64, updatable = false)
    private AuditAction actionType;

    @Column(name = "entity_type", nullable = false, length = 32, updatable = false)
    private String entityType;

    @Column(name = "entity_id", nullable = false, updatable = false)
    private UUID entityId;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    @Column(name = "platform_action", nullable = false, updatable = false)
    private boolean platformAction;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "metadata", nullable = false, columnDefinition = "jsonb", updatable = false)
    private Map<String, String> metadata;

    protected AuditEventJpaEntity() {
    }

    public static AuditEventJpaEntity fromDomain(AuditEvent event) {
        AuditEventJpaEntity entity = new AuditEventJpaEntity();
        entity.id = event.id();
        entity.actorUserId = event.actorUserId();
        entity.tenantId = event.tenantId();
        entity.actionType = event.actionType();
        entity.entityType = event.entityType();
        entity.entityId = event.entityId();
        entity.occurredAt = event.occurredAt();
        entity.platformAction = event.platformAction();
        entity.metadata = event.metadata();
        return entity;
    }

    public AuditEvent toDomain() {
        return new AuditEvent(
                id,
                actorUserId,
                tenantId,
                actionType,
                entityType,
                entityId,
                occurredAt,
                platformAction,
                metadata);
    }
}
