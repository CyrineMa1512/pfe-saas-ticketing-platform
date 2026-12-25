package com.pfesaas.platform.subscription.persistence;

import com.pfesaas.platform.subscription.TenantSubscriptionStatus;
import com.pfesaas.platform.subscription.DashboardSubscriptionProjection;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TenantSubscriptionRepository extends JpaRepository<TenantSubscriptionJpaEntity, UUID> {

    long countByStatus(TenantSubscriptionStatus status);

    boolean existsByTenantIdAndStatus(UUID tenantId, TenantSubscriptionStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select subscription
            from TenantSubscriptionJpaEntity subscription
            where subscription.tenantId = :tenantId
              and subscription.status = :status
            """)
    Optional<TenantSubscriptionJpaEntity> findByTenantIdAndStatusForUpdate(
            @Param("tenantId") UUID tenantId, @Param("status") TenantSubscriptionStatus status);

    Optional<TenantSubscriptionJpaEntity> findFirstByTenantIdOrderByCreatedAtDescIdDesc(UUID tenantId);

    List<TenantSubscriptionJpaEntity> findAllByTenantIdOrderByCreatedAtAscIdAsc(UUID tenantId);

    @Query("""
            select new com.pfesaas.platform.subscription.DashboardSubscriptionProjection(
                subscription.id,
                plan.id,
                plan.name,
                subscription.status,
                subscription.startAt,
                subscription.endAt,
                plan.maxOpenTickets)
            from TenantSubscriptionJpaEntity subscription
            join SubscriptionPlanJpaEntity plan on plan.id = subscription.planId
            where subscription.tenantId = :tenantId
              and subscription.status = com.pfesaas.platform.subscription.TenantSubscriptionStatus.ACTIVE
              and subscription.startAt <= CURRENT_TIMESTAMP
              and (subscription.endAt is null or subscription.endAt > CURRENT_TIMESTAMP)
              and plan.status = com.pfesaas.platform.subscription.SubscriptionPlanStatus.ACTIVE
            """)
    Optional<DashboardSubscriptionProjection> findDashboardSubscription(@Param("tenantId") UUID tenantId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select subscription
            from TenantSubscriptionJpaEntity subscription
            where subscription.id = :subscriptionId and subscription.tenantId = :tenantId
            """)
    Optional<TenantSubscriptionJpaEntity> findByIdAndTenantIdForUpdate(
            @Param("subscriptionId") UUID subscriptionId, @Param("tenantId") UUID tenantId);
}
