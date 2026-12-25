package com.pfesaas.platform.audit;

import com.pfesaas.platform.audit.persistence.AuditEventJpaEntity;
import com.pfesaas.platform.audit.persistence.AuditEventRepository;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditEventService {

    private static final java.util.Set<String> SENSITIVE_METADATA_KEYS = java.util.Set.of(
            "password", "passwordhash", "sessionid", "csrftoken", "invitationtoken", "resettoken", "comment",
            "description", "content", "token", "accesstoken", "refreshtoken", "credential");

    private final AuditEventRepository repository;

    public AuditEventService(AuditEventRepository repository) {
        this.repository = repository;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void record(
            UUID actorUserId,
            UUID tenantId,
            AuditAction action,
            String entityType,
            UUID entityId,
            boolean platformAction,
            Map<String, String> metadata) {
        Objects.requireNonNull(actorUserId, "actorUserId is required");
        Objects.requireNonNull(action, "action is required");
        Objects.requireNonNull(entityType, "entityType is required");
        Objects.requireNonNull(entityId, "entityId is required");
        Map<String, String> safeMetadata = metadata == null ? Map.of() : Map.copyOf(metadata);
        if (safeMetadata.keySet().stream().anyMatch(key ->
                SENSITIVE_METADATA_KEYS.contains(key.replace("_", "").toLowerCase(java.util.Locale.ROOT)))) {
            throw new IllegalArgumentException("Sensitive data cannot be written to audit metadata");
        }
        Instant occurredAt = Instant.now();
        repository.save(AuditEventJpaEntity.fromDomain(new AuditEvent(
                UUID.randomUUID(),
                actorUserId,
                tenantId,
                action,
                entityType,
                entityId,
                occurredAt,
                platformAction,
                safeMetadata)));
    }

    @Transactional(readOnly = true)
    public Page<AuditEvent> tenantHistory(UUID tenantId, boolean ticketEventsOnly, Pageable pageable) {
        Page<AuditEventJpaEntity> events = ticketEventsOnly
                ? repository.findByTenantIdAndEntityTypeOrderByOccurredAtDescIdDesc(
                        tenantId, "TICKET", pageable)
                : repository.findByTenantIdOrderByOccurredAtDescIdDesc(tenantId, pageable);
        return events.map(AuditEventJpaEntity::toDomain);
    }

    @Transactional(readOnly = true)
    public Page<AuditEvent> platformHistory(Pageable pageable) {
        return repository.findByPlatformActionTrueOrderByOccurredAtDescIdDesc(pageable)
                .map(AuditEventJpaEntity::toDomain);
    }
}
