package com.pfesaas.platform.subscription.persistence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SubscriptionPlanRepository extends JpaRepository<SubscriptionPlanJpaEntity, UUID> {

    List<SubscriptionPlanJpaEntity> findAllByOrderByCreatedAtAscIdAsc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select plan from SubscriptionPlanJpaEntity plan where plan.id = :planId")
    Optional<SubscriptionPlanJpaEntity> findByIdForUpdate(@Param("planId") UUID planId);
}
