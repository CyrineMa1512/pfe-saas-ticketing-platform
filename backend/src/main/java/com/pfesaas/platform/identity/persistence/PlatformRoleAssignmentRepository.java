package com.pfesaas.platform.identity.persistence;

import com.pfesaas.platform.identity.PlatformRole;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PlatformRoleAssignmentRepository
        extends JpaRepository<PlatformRoleAssignmentJpaEntity, PlatformRoleAssignmentId> {

    List<PlatformRoleAssignmentJpaEntity> findAllByUserIdOrderByRoleAsc(UUID userId);

    boolean existsByUserIdAndRole(UUID userId, PlatformRole role);
}
