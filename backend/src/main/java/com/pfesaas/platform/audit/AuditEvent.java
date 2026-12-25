package com.pfesaas.platform.audit;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record AuditEvent(
        UUID id,
        UUID actorUserId,
        UUID tenantId,
        AuditAction actionType,
        String entityType,
        UUID entityId,
        Instant occurredAt,
        boolean platformAction,
        Map<String, String> metadata) {
}
