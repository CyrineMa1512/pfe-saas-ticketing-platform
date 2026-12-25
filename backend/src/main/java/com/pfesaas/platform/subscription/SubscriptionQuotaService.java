package com.pfesaas.platform.subscription;

import com.pfesaas.platform.membership.MembershipStatus;
import com.pfesaas.platform.membership.persistence.MembershipRepository;
import com.pfesaas.platform.shared.exception.EntityNotFoundException;
import com.pfesaas.platform.subscription.persistence.SubscriptionPlanJpaEntity;
import com.pfesaas.platform.subscription.persistence.SubscriptionPlanRepository;
import com.pfesaas.platform.subscription.persistence.TenantSubscriptionJpaEntity;
import com.pfesaas.platform.subscription.persistence.TenantSubscriptionRepository;
import com.pfesaas.platform.tenant.persistence.TenantRepository;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SubscriptionQuotaService {

    private final TenantRepository tenantRepository;
    private final TenantSubscriptionRepository subscriptionRepository;
    private final SubscriptionPlanRepository planRepository;
    private final MembershipRepository membershipRepository;

    public SubscriptionQuotaService(
            TenantRepository tenantRepository,
            TenantSubscriptionRepository subscriptionRepository,
            SubscriptionPlanRepository planRepository,
            MembershipRepository membershipRepository) {
        this.tenantRepository = tenantRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.planRepository = planRepository;
        this.membershipRepository = membershipRepository;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void requireActiveMemberCapacity(UUID tenantId) {
        SubscriptionQuotaLimits limits = requireCurrentQuotaLimits(tenantId);
        long activeMembers = membershipRepository.countByTenantIdAndStatus(tenantId, MembershipStatus.ACTIVE);
        if (activeMembers >= limits.maxActiveMembers()) {
            throw new ActiveMemberQuotaExceededException();
        }
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public SubscriptionQuotaLimits requireCurrentQuotaLimits(UUID tenantId) {
        SubscriptionPlanJpaEntity plan = resolveCurrentPlan(tenantId);
        return new SubscriptionQuotaLimits(plan.getMaxOpenTickets(), plan.getMaxActiveMembers());
    }

    private SubscriptionPlanJpaEntity resolveCurrentPlan(UUID tenantId) {
        Objects.requireNonNull(tenantId, "tenantId is required");
        tenantRepository.findByIdForUpdate(tenantId)
                .orElseThrow(() -> new EntityNotFoundException("Tenant"));

        Instant now = Instant.now();
        TenantSubscriptionJpaEntity subscription = subscriptionRepository
                .findByTenantIdAndStatusForUpdate(tenantId, TenantSubscriptionStatus.ACTIVE)
                .orElseGet(() -> latestSubscriptionOrThrow(tenantId));
        if (subscription.getEndAt() != null && !subscription.getEndAt().isAfter(now)) {
            throw new ExpiredSubscriptionQuotaException();
        }

        SubscriptionPlanJpaEntity plan = planRepository.findByIdForUpdate(subscription.getPlanId())
                .orElseThrow(() -> new EntityNotFoundException("Subscription plan"));
        if (plan.getStatus() != SubscriptionPlanStatus.ACTIVE) {
            throw new InactivePlanQuotaException();
        }
        return plan;
    }

    private TenantSubscriptionJpaEntity latestSubscriptionOrThrow(UUID tenantId) {
        TenantSubscriptionJpaEntity latest = subscriptionRepository
                .findFirstByTenantIdOrderByCreatedAtDescIdDesc(tenantId)
                .orElseThrow(MissingActiveSubscriptionException::new);
        if (latest.getStatus() == TenantSubscriptionStatus.EXPIRED) {
            throw new ExpiredSubscriptionQuotaException();
        }
        throw new MissingActiveSubscriptionException();
    }
}
