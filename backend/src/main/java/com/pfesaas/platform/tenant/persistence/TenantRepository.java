package com.pfesaas.platform.tenant.persistence;

import com.pfesaas.platform.tenant.TenantStatus;
import java.util.List;
import java.util.UUID;
import java.util.Optional;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

public interface TenantRepository extends JpaRepository<TenantJpaEntity, UUID> {

    boolean existsByIdAndStatus(UUID id, TenantStatus status);

    List<TenantJpaEntity> findAllByOrderByCreatedAtAscIdAsc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select tenant from TenantJpaEntity tenant where tenant.id = :tenantId")
    Optional<TenantJpaEntity> findByIdForUpdate(@Param("tenantId") UUID tenantId);

    long countByStatus(TenantStatus status);
}
