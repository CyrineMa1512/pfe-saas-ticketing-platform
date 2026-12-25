package com.pfesaas.platform.membership.persistence;

import com.pfesaas.platform.membership.MembershipRole;
import com.pfesaas.platform.membership.MembershipStatus;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MembershipRepository extends JpaRepository<MembershipJpaEntity, UUID> {

    Optional<MembershipJpaEntity> findByUserIdAndTenantId(UUID userId, UUID tenantId);

    Optional<MembershipJpaEntity> findByIdAndTenantId(UUID membershipId, UUID tenantId);

    boolean existsByUserIdAndTenantId(UUID userId, UUID tenantId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select membership
            from MembershipJpaEntity membership
            where membership.id = :membershipId and membership.tenantId = :tenantId
            """)
    Optional<MembershipJpaEntity> findByIdAndTenantIdForUpdate(
            @Param("membershipId") UUID membershipId, @Param("tenantId") UUID tenantId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select membership
            from MembershipJpaEntity membership
            where membership.userId = :userId and membership.tenantId = :tenantId
            """)
    Optional<MembershipJpaEntity> findByUserIdAndTenantIdForUpdate(
            @Param("userId") UUID userId, @Param("tenantId") UUID tenantId);

    Optional<MembershipJpaEntity> findByUserIdAndTenantIdAndStatus(
            UUID userId, UUID tenantId, MembershipStatus status);

    boolean existsByUserIdAndTenantIdAndStatus(UUID userId, UUID tenantId, MembershipStatus status);

    boolean existsByUserIdAndTenantIdAndStatusAndRole(
            UUID userId, UUID tenantId, MembershipStatus status, MembershipRole role);

    List<MembershipJpaEntity> findAllByUserIdOrderByCreatedAtAsc(UUID userId);

    @Query("""
            SELECT new com.pfesaas.platform.membership.persistence.UserMembershipSummary(
                membership.tenantId,
                tenant.name,
                membership.role,
                membership.status)
            FROM MembershipJpaEntity membership
            JOIN TenantJpaEntity tenant ON tenant.id = membership.tenantId
            WHERE membership.userId = :userId
            ORDER BY membership.createdAt ASC, membership.id ASC
            """)
    List<UserMembershipSummary> findMembershipSummariesForUser(@Param("userId") UUID userId);

    @Query(
            value = """
                    select new com.pfesaas.platform.membership.persistence.TenantMemberProjection(
                        membership.id,
                        membership.userId,
                        member.email,
                        member.displayName,
                        membership.role,
                        membership.status,
                        membership.createdAt,
                        membership.updatedAt)
                    from MembershipJpaEntity membership
                    join UserJpaEntity member on member.id = membership.userId
                    where membership.tenantId = :tenantId
                    order by membership.createdAt asc, membership.id asc
                    """,
            countQuery = """
                    select count(membership)
                    from MembershipJpaEntity membership
                    where membership.tenantId = :tenantId
                    """)
    Page<TenantMemberProjection> findTenantMembersByTenantId(
            @Param("tenantId") UUID tenantId, Pageable pageable);

    long countByTenantIdAndStatusAndRole(
            UUID tenantId, MembershipStatus status, MembershipRole role);

    long countByTenantIdAndStatus(UUID tenantId, MembershipStatus status);

    long countByStatus(MembershipStatus status);
}
