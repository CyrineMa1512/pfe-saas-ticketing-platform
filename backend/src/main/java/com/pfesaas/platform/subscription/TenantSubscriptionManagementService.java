package com.pfesaas.platform.subscription;

import com.pfesaas.platform.audit.AuditAction;
import com.pfesaas.platform.audit.AuditEventService;
import com.pfesaas.platform.identity.IdentityService;
import com.pfesaas.platform.identity.PlatformRole;
import com.pfesaas.platform.shared.exception.AccessDeniedDomainException;
import com.pfesaas.platform.shared.exception.EntityNotFoundException;
import com.pfesaas.platform.subscription.persistence.SubscriptionPlanJpaEntity;
import com.pfesaas.platform.subscription.persistence.SubscriptionPlanRepository;
import com.pfesaas.platform.subscription.persistence.TenantSubscriptionJpaEntity;
import com.pfesaas.platform.subscription.persistence.TenantSubscriptionRepository;
import com.pfesaas.platform.tenant.persistence.TenantRepository;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TenantSubscriptionManagementService {

    private final TenantSubscriptionRepository subscriptionRepository;
    private final SubscriptionPlanRepository planRepository;
    private final TenantRepository tenantRepository;
    private final IdentityService identityService;
    private final AuditEventService auditEventService;

    public TenantSubscriptionManagementService(
            TenantSubscriptionRepository subscriptionRepository,
            SubscriptionPlanRepository planRepository,
            TenantRepository tenantRepository,
            IdentityService identityService,
            AuditEventService auditEventService) {
        this.subscriptionRepository = subscriptionRepository;
        this.planRepository = planRepository;
        this.tenantRepository = tenantRepository;
        this.identityService = identityService;
        this.auditEventService = auditEventService;
    }

    @Transactional
    public TenantSubscription create(
            UUID actorUserId, UUID tenantId, UUID planId, Instant startAt, Instant endAt) {
        requireSuperAdmin(actorUserId);
        lockTenant(tenantId);
        validatePeriod(startAt, endAt);
        lockActivePlan(planId);
        if (subscriptionRepository.existsByTenantIdAndStatus(tenantId, TenantSubscriptionStatus.ACTIVE)) {
            throw new ActiveSubscriptionConflictException();
        }

        Instant now = Instant.now();
        TenantSubscription subscription = new TenantSubscription(
                UUID.randomUUID(),
                tenantId,
                planId,
                TenantSubscriptionStatus.ACTIVE,
                startAt,
                endAt,
                now,
                now);
        TenantSubscription created = subscriptionRepository
                .saveAndFlush(TenantSubscriptionJpaEntity.fromDomain(subscription))
                .toDomain();
        auditEventService.record(
                actorUserId,
                tenantId,
                AuditAction.SUBSCRIPTION_CREATED,
                "SUBSCRIPTION",
                created.id(),
                true,
                java.util.Map.of("planId", planId.toString()));
        return created;
    }

    @Transactional(readOnly = true)
    public TenantSubscriptionHistory historyForPlatform(UUID actorUserId, UUID tenantId) {
        requireSuperAdmin(actorUserId);
        Objects.requireNonNull(tenantId, "tenantId is required");
        if (!tenantRepository.existsById(tenantId)) {
            throw new EntityNotFoundException("Tenant");
        }
        return readHistory(tenantId);
    }

    @Transactional(readOnly = true)
    public TenantSubscriptionHistory historyForTenant(UUID tenantId) {
        Objects.requireNonNull(tenantId, "tenantId is required");
        return readHistory(tenantId);
    }

    @Transactional
    public TenantSubscription cancel(UUID actorUserId, UUID tenantId, UUID subscriptionId) {
        requireSuperAdmin(actorUserId);
        lockTenant(tenantId);
        TenantSubscriptionJpaEntity entity = findTenantSubscriptionForUpdate(tenantId, subscriptionId);
        TenantSubscription subscription = entity.toDomain();
        if (subscription.status() != TenantSubscriptionStatus.ACTIVE) {
            throw new SubscriptionStateConflictException();
        }
        Instant now = Instant.now();
        if (!now.isAfter(subscription.startAt())) {
            throw new SubscriptionStateConflictException();
        }
        entity.close(TenantSubscriptionStatus.CANCELLED, now, now);
        TenantSubscription cancelled = subscriptionRepository.saveAndFlush(entity).toDomain();
        auditEventService.record(
                actorUserId,
                tenantId,
                AuditAction.SUBSCRIPTION_CANCELLED,
                "SUBSCRIPTION",
                cancelled.id(),
                true,
                java.util.Map.of());
        return cancelled;
    }

    @Transactional
    public TenantSubscription changePlan(
            UUID actorUserId, UUID tenantId, UUID subscriptionId, UUID newPlanId) {
        requireSuperAdmin(actorUserId);
        lockTenant(tenantId);
        TenantSubscriptionJpaEntity oldEntity = findTenantSubscriptionForUpdate(tenantId, subscriptionId);
        TenantSubscription oldSubscription = oldEntity.toDomain();
        if (oldSubscription.status() != TenantSubscriptionStatus.ACTIVE) {
            throw new SubscriptionStateConflictException();
        }
        SubscriptionPlanJpaEntity newPlan = lockActivePlan(newPlanId);
        Instant changedAt = Instant.now();
        if (!changedAt.isAfter(oldSubscription.startAt())) {
            throw new SubscriptionStateConflictException();
        }

        oldEntity.close(TenantSubscriptionStatus.CANCELLED, changedAt, changedAt);
        subscriptionRepository.saveAndFlush(oldEntity);

        TenantSubscription replacement = new TenantSubscription(
                UUID.randomUUID(),
                tenantId,
                newPlan.getId(),
                TenantSubscriptionStatus.ACTIVE,
                changedAt,
                null,
                changedAt,
                changedAt);
        TenantSubscription createdReplacement = subscriptionRepository
                .saveAndFlush(TenantSubscriptionJpaEntity.fromDomain(replacement))
                .toDomain();
        auditEventService.record(
                actorUserId,
                tenantId,
                AuditAction.SUBSCRIPTION_PLAN_CHANGED,
                "SUBSCRIPTION",
                createdReplacement.id(),
                true,
                java.util.Map.of(
                        "previousPlanId", oldSubscription.planId().toString(),
                        "newPlanId", newPlanId.toString()));
        return createdReplacement;
    }

    private TenantSubscriptionHistory readHistory(UUID tenantId) {
        List<TenantSubscription> history = subscriptionRepository
                .findAllByTenantIdOrderByCreatedAtAscIdAsc(tenantId).stream()
                .map(TenantSubscriptionJpaEntity::toDomain)
                .toList();
        TenantSubscription current = history.stream()
                .filter(value -> value.status() == TenantSubscriptionStatus.ACTIVE)
                .findFirst()
                .orElse(null);
        return new TenantSubscriptionHistory(current, history);
    }

    private void lockTenant(UUID tenantId) {
        Objects.requireNonNull(tenantId, "tenantId is required");
        tenantRepository.findByIdForUpdate(tenantId).orElseThrow(() -> new EntityNotFoundException("Tenant"));
    }

    private SubscriptionPlanJpaEntity lockActivePlan(UUID planId) {
        Objects.requireNonNull(planId, "planId is required");
        SubscriptionPlanJpaEntity plan = planRepository.findByIdForUpdate(planId)
                .orElseThrow(() -> new EntityNotFoundException("Subscription plan"));
        if (plan.getStatus() != SubscriptionPlanStatus.ACTIVE) {
            throw new InactiveSubscriptionPlanException();
        }
        return plan;
    }

    private TenantSubscriptionJpaEntity findTenantSubscriptionForUpdate(UUID tenantId, UUID subscriptionId) {
        Objects.requireNonNull(subscriptionId, "subscriptionId is required");
        return subscriptionRepository.findByIdAndTenantIdForUpdate(subscriptionId, tenantId)
                .orElseThrow(() -> new EntityNotFoundException("Subscription"));
    }

    private void validatePeriod(Instant startAt, Instant endAt) {
        Objects.requireNonNull(startAt, "startAt is required");
        Instant now = Instant.now();
        if (startAt.isAfter(now)
                || endAt != null && (!endAt.isAfter(startAt) || !endAt.isAfter(now))) {
            throw new InvalidSubscriptionPeriodException();
        }
    }

    private void requireSuperAdmin(UUID actorUserId) {
        Objects.requireNonNull(actorUserId, "actorUserId is required");
        if (!identityService.hasPlatformRole(actorUserId, PlatformRole.SUPER_ADMIN)) {
            throw new AccessDeniedDomainException();
        }
    }
}
