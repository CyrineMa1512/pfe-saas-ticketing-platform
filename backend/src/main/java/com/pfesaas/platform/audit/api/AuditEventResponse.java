package com.pfesaas.platform.audit.api;

import com.pfesaas.platform.audit.AuditAction;
import com.pfesaas.platform.audit.AuditEvent;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record AuditEventResponse(
        UUID id,
        UUID actorUserId,
        UUID tenantId,
        AuditAction actionType,
        String entityType,
        UUID entityId,
        Instant occurredAt,
        Map<String, String> metadata) {

    public static AuditEventResponse from(AuditEvent event) {
        return new AuditEventResponse(
                event.id(),
                event.actorUserId(),
                event.tenantId(),
                event.actionType(),
                event.entityType(),
                event.entityId(),
                event.occurredAt(),
                event.metadata());
    }
}
