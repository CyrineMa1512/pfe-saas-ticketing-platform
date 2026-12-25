package com.pfesaas.platform.tenant;

import com.pfesaas.platform.audit.AuditAction;
import com.pfesaas.platform.audit.AuditEventService;
import com.pfesaas.platform.identity.IdentityService;
import com.pfesaas.platform.identity.PlatformRole;
import com.pfesaas.platform.shared.exception.AccessDeniedDomainException;
import com.pfesaas.platform.shared.exception.EntityNotFoundException;
import com.pfesaas.platform.tenant.persistence.TenantJpaEntity;
import com.pfesaas.platform.tenant.persistence.TenantRepository;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TenantService {

    private final TenantRepository tenantRepository;
    private final IdentityService identityService;
    private final AuditEventService auditEventService;

    public TenantService(
            TenantRepository tenantRepository,
            IdentityService identityService,
            AuditEventService auditEventService) {
        this.tenantRepository = tenantRepository;
        this.identityService = identityService;
        this.auditEventService = auditEventService;
    }

    @Transactional(readOnly = true)
    public Tenant getTenant(UUID tenantId) {
        Objects.requireNonNull(tenantId, "tenantId is required");
        return tenantRepository.findById(tenantId)
                .map(entity -> entity.toDomain())
                .orElseThrow(() -> new EntityNotFoundException("Tenant"));
    }

    @Transactional(readOnly = true)
    public boolean isActive(UUID tenantId) {
        Objects.requireNonNull(tenantId, "tenantId is required");
        return tenantRepository.existsByIdAndStatus(tenantId, TenantStatus.ACTIVE);
    }

    @Transactional
    public Tenant createTenant(UUID actorUserId, String name) {
        requirePlatformSuperAdmin(actorUserId);
        Instant now = Instant.now();
        Tenant tenant = new Tenant(UUID.randomUUID(), name, TenantStatus.ACTIVE, now, now);
        Tenant saved = tenantRepository.save(TenantJpaEntity.fromDomain(tenant)).toDomain();
        auditEventService.record(
                actorUserId, saved.id(), AuditAction.TENANT_CREATED, "TENANT", saved.id(), true, java.util.Map.of());
        return saved;
    }

    @Transactional(readOnly = true)
    public List<Tenant> listTenants(UUID actorUserId) {
        requirePlatformSuperAdmin(actorUserId);
        return tenantRepository.findAllByOrderByCreatedAtAscIdAsc().stream()
                .map(TenantJpaEntity::toDomain)
                .toList();
    }

    @Transactional
    public Tenant updateStatus(
            UUID actorUserId, UUID tenantId, TenantStatus newStatus, Instant changedAt) {
        requirePlatformSuperAdmin(actorUserId);
        Objects.requireNonNull(tenantId, "tenantId is required");
        Objects.requireNonNull(newStatus, "newStatus is required");
        Objects.requireNonNull(changedAt, "changedAt is required");

        var tenant = tenantRepository.findByIdForUpdate(tenantId)
                .orElseThrow(() -> new EntityNotFoundException("Tenant"));
        TenantStatus previousStatus = tenant.toDomain().status();
        tenant.updateStatus(newStatus, changedAt);
        Tenant updated = tenantRepository.save(tenant).toDomain();
        if (previousStatus != updated.status()) {
            AuditAction action = updated.status() == TenantStatus.SUSPENDED
                    ? AuditAction.TENANT_SUSPENDED
                    : AuditAction.TENANT_REACTIVATED;
            auditEventService.record(
                    actorUserId,
                    tenantId,
                    action,
                    "TENANT",
                    tenantId,
                    true,
                    java.util.Map.of("status", updated.status().name()));
        }
        return updated;
    }

    private void requirePlatformSuperAdmin(UUID actorUserId) {
        Objects.requireNonNull(actorUserId, "actorUserId is required");
        if (!identityService.hasPlatformRole(actorUserId, PlatformRole.SUPER_ADMIN)) {
            throw new AccessDeniedDomainException();
        }
    }
}
