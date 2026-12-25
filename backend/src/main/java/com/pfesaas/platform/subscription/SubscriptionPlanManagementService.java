package com.pfesaas.platform.subscription;

import com.pfesaas.platform.catalog.CatalogServiceStatus;
import com.pfesaas.platform.catalog.persistence.CatalogServiceJpaEntity;
import com.pfesaas.platform.catalog.persistence.CatalogServiceRepository;
import com.pfesaas.platform.identity.IdentityService;
import com.pfesaas.platform.identity.PlatformRole;
import com.pfesaas.platform.shared.exception.AccessDeniedDomainException;
import com.pfesaas.platform.shared.exception.EntityNotFoundException;
import com.pfesaas.platform.subscription.persistence.SubscriptionPlanJpaEntity;
import com.pfesaas.platform.subscription.persistence.SubscriptionPlanRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SubscriptionPlanManagementService {

    private final SubscriptionPlanRepository planRepository;
    private final CatalogServiceRepository catalogServiceRepository;
    private final IdentityService identityService;

    public SubscriptionPlanManagementService(
            SubscriptionPlanRepository planRepository,
            CatalogServiceRepository catalogServiceRepository,
            IdentityService identityService) {
        this.planRepository = planRepository;
        this.catalogServiceRepository = catalogServiceRepository;
        this.identityService = identityService;
    }

    @Transactional
    public SubscriptionPlan create(
            UUID actorUserId,
            String name,
            String description,
            BigDecimal price,
            String currency,
            BillingInterval billingInterval,
            int maxOpenTickets,
            int maxActiveMembers,
            List<UUID> serviceIds) {
        requireSuperAdmin(actorUserId);
        Instant now = Instant.now();
        Set<UUID> requestedServiceIds = validateServiceIds(serviceIds);
        SubscriptionPlan plan = new SubscriptionPlan(
                UUID.randomUUID(),
                name,
                description,
                price,
                currency,
                billingInterval,
                maxOpenTickets,
                maxActiveMembers,
                requestedServiceIds,
                SubscriptionPlanStatus.ACTIVE,
                now,
                now);
        return planRepository
                .save(SubscriptionPlanJpaEntity.fromDomain(plan, loadActiveServices(requestedServiceIds)))
                .toDomain();
    }

    @Transactional(readOnly = true)
    public List<SubscriptionPlan> list(UUID actorUserId) {
        requireSuperAdmin(actorUserId);
        return planRepository.findAllByOrderByCreatedAtAscIdAsc().stream()
                .map(SubscriptionPlanJpaEntity::toDomain)
                .toList();
    }

    @Transactional(readOnly = true)
    public SubscriptionPlan get(UUID actorUserId, UUID planId) {
        requireSuperAdmin(actorUserId);
        return findPlan(planId).toDomain();
    }

    @Transactional
    public SubscriptionPlan update(
            UUID actorUserId,
            UUID planId,
            String name,
            String description,
            BigDecimal price,
            String currency,
            BillingInterval billingInterval,
            int maxOpenTickets,
            int maxActiveMembers,
            List<UUID> serviceIds) {
        requireSuperAdmin(actorUserId);
        SubscriptionPlanJpaEntity entity = findPlan(planId);
        Set<UUID> requestedServiceIds = validateServiceIds(serviceIds);
        SubscriptionPlan updated = entity.toDomain().withDetails(
                name,
                description,
                price,
                currency,
                billingInterval,
                maxOpenTickets,
                maxActiveMembers,
                requestedServiceIds,
                Instant.now());
        entity.update(updated, loadActiveServices(requestedServiceIds));
        return planRepository.save(entity).toDomain();
    }

    @Transactional
    public SubscriptionPlan updateStatus(
            UUID actorUserId, UUID planId, SubscriptionPlanStatus status) {
        requireSuperAdmin(actorUserId);
        SubscriptionPlanJpaEntity entity = findPlan(planId);
        entity.update(entity.toDomain().withStatus(status, Instant.now()), entity.getServices());
        return planRepository.save(entity).toDomain();
    }

    private SubscriptionPlanJpaEntity findPlan(UUID planId) {
        Objects.requireNonNull(planId, "planId is required");
        return planRepository.findById(planId).orElseThrow(() -> new EntityNotFoundException("Subscription plan"));
    }

    private Set<UUID> validateServiceIds(List<UUID> serviceIds) {
        Objects.requireNonNull(serviceIds, "serviceIds is required");
        Set<UUID> uniqueIds = new HashSet<>(serviceIds);
        if (uniqueIds.size() != serviceIds.size() || uniqueIds.contains(null)) {
            throw new InvalidPlanServicesException();
        }
        return Set.copyOf(uniqueIds);
    }

    private Set<CatalogServiceJpaEntity> loadActiveServices(Set<UUID> serviceIds) {
        List<CatalogServiceJpaEntity> services = catalogServiceRepository.findAllById(serviceIds);
        if (services.size() != serviceIds.size()
                || services.stream().anyMatch(service -> service.getStatus() != CatalogServiceStatus.ACTIVE)) {
            throw new InvalidPlanServicesException();
        }
        return new HashSet<>(services);
    }

    private void requireSuperAdmin(UUID actorUserId) {
        Objects.requireNonNull(actorUserId, "actorUserId is required");
        if (!identityService.hasPlatformRole(actorUserId, PlatformRole.SUPER_ADMIN)) {
            throw new AccessDeniedDomainException();
        }
    }
}
