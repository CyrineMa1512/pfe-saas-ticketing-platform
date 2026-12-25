package com.pfesaas.platform.audit.persistence;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AuditEventRepository extends JpaRepository<AuditEventJpaEntity, UUID> {

    Page<AuditEventJpaEntity> findByTenantIdOrderByOccurredAtDescIdDesc(UUID tenantId, Pageable pageable);

    Page<AuditEventJpaEntity> findByTenantIdAndEntityTypeOrderByOccurredAtDescIdDesc(
            UUID tenantId, String entityType, Pageable pageable);

    Page<AuditEventJpaEntity> findByPlatformActionTrueOrderByOccurredAtDescIdDesc(Pageable pageable);
}
