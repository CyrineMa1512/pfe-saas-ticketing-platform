package com.pfesaas.platform.membership;

import com.pfesaas.platform.audit.AuditAction;
import com.pfesaas.platform.audit.AuditEventService;
import com.pfesaas.platform.identity.UserStatus;
import com.pfesaas.platform.identity.persistence.UserRepository;
import com.pfesaas.platform.membership.persistence.MembershipJpaEntity;
import com.pfesaas.platform.membership.persistence.MembershipRepository;
import com.pfesaas.platform.membership.persistence.TenantMemberProjection;
import com.pfesaas.platform.membership.persistence.UserMembershipSummary;
import com.pfesaas.platform.shared.exception.AccessDeniedDomainException;
import com.pfesaas.platform.shared.exception.EntityNotFoundException;
import com.pfesaas.platform.shared.exception.LastTenantAdminException;
import com.pfesaas.platform.subscription.SubscriptionQuotaService;
import com.pfesaas.platform.tenant.Tenant;
import com.pfesaas.platform.tenant.TenantStatus;
import com.pfesaas.platform.tenant.persistence.TenantRepository;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MembershipService {

    private final MembershipRepository membershipRepository;
    private final UserRepository userRepository;
    private final TenantRepository tenantRepository;
    private final SubscriptionQuotaService subscriptionQuotaService;
    private final AuditEventService auditEventService;

    public MembershipService(
            MembershipRepository membershipRepository,
            UserRepository userRepository,
            TenantRepository tenantRepository,
            SubscriptionQuotaService subscriptionQuotaService,
            AuditEventService auditEventService) {
        this.membershipRepository = membershipRepository;
        this.userRepository = userRepository;
        this.tenantRepository = tenantRepository;
        this.subscriptionQuotaService = subscriptionQuotaService;
        this.auditEventService = auditEventService;
    }

    @Transactional(readOnly = true)
    public Optional<Membership> findMembership(UUID userId, UUID tenantId) {
        requireIds(userId, tenantId);
        return membershipRepository.findByUserIdAndTenantId(userId, tenantId)
                .map(MembershipJpaEntity::toDomain);
    }

    @Transactional(readOnly = true)
    public Optional<Membership> findActiveMembership(UUID userId, UUID tenantId) {
        requireIds(userId, tenantId);
        if (!userRepository.existsByIdAndStatus(userId, UserStatus.ACTIVE)
                || !tenantRepository.existsByIdAndStatus(tenantId, TenantStatus.ACTIVE)) {
            return Optional.empty();
        }
        return membershipRepository.findByUserIdAndTenantIdAndStatus(
                        userId, tenantId, MembershipStatus.ACTIVE)
                .map(MembershipJpaEntity::toDomain);
    }

    @Transactional(readOnly = true)
    public List<Membership> findMembershipsForUser(UUID userId) {
        Objects.requireNonNull(userId, "userId is required");
        return membershipRepository.findAllByUserIdOrderByCreatedAtAsc(userId).stream()
                .map(MembershipJpaEntity::toDomain)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<UserMembershipSummary> findUserMembershipSummaries(UUID userId) {
        Objects.requireNonNull(userId, "userId is required");
        return membershipRepository.findMembershipSummariesForUser(userId);
    }

    @Transactional(readOnly = true)
    public Page<TenantMemberProjection> listTenantMembers(UUID actorUserId, UUID tenantId, Pageable pageable) {
        requireIds(actorUserId, tenantId);
        Objects.requireNonNull(pageable, "pageable is required");
        requireActiveTenantAdmin(actorUserId, tenantId);
        return membershipRepository.findTenantMembersByTenantId(tenantId, pageable);
    }

    @Transactional
    public Membership addMember(
            UUID actorUserId, UUID targetUserId, UUID tenantId, MembershipRole role, Instant createdAt) {
        Objects.requireNonNull(actorUserId, "actorUserId is required");
        Objects.requireNonNull(targetUserId, "targetUserId is required");
        Objects.requireNonNull(tenantId, "tenantId is required");
        Objects.requireNonNull(role, "role is required");
        Objects.requireNonNull(createdAt, "createdAt is required");

        lockActiveTenantAndRequireAdmin(actorUserId, tenantId);
        if (!userRepository.existsById(targetUserId)) {
            throw new EntityNotFoundException("User");
        }
        if (membershipRepository.existsByUserIdAndTenantId(targetUserId, tenantId)) {
            throw new DuplicateMembershipException();
        }
        subscriptionQuotaService.requireActiveMemberCapacity(tenantId);

        Membership membership = new Membership(
                UUID.randomUUID(),
                targetUserId,
                tenantId,
                role,
                MembershipStatus.ACTIVE,
                createdAt,
                createdAt);
        Membership saved = membershipRepository.saveAndFlush(MembershipJpaEntity.fromDomain(membership)).toDomain();
        auditEventService.record(
                actorUserId,
                tenantId,
                AuditAction.TENANT_MEMBER_ADDED,
                "MEMBERSHIP",
                saved.id(),
                false,
                java.util.Map.of("role", saved.role().name()));
        return saved;
    }

    @Transactional(readOnly = true)
    public boolean hasActiveRole(UUID userId, UUID tenantId, MembershipRole role) {
        requireIds(userId, tenantId);
        Objects.requireNonNull(role, "role is required");
        return userRepository.existsByIdAndStatus(userId, UserStatus.ACTIVE)
                && tenantRepository.existsByIdAndStatus(tenantId, TenantStatus.ACTIVE)
                && membershipRepository.existsByUserIdAndTenantIdAndStatusAndRole(
                        userId, tenantId, MembershipStatus.ACTIVE, role);
    }

    @Transactional
    public Membership updateStatus(
            UUID actorUserId,
            UUID targetUserId,
            UUID tenantId,
            MembershipStatus newStatus,
            Instant changedAt) {
        Objects.requireNonNull(actorUserId, "actorUserId is required");
        requireIds(targetUserId, tenantId);
        Objects.requireNonNull(newStatus, "newStatus is required");
        Objects.requireNonNull(changedAt, "changedAt is required");

        MembershipJpaEntity membership = lockAuthorizedMembership(
                actorUserId,
                tenantId,
                () -> membershipRepository.findByUserIdAndTenantIdForUpdate(targetUserId, tenantId));
        Membership currentMembership = membership.toDomain();
        requireCapacityWhenReactivating(tenantId, currentMembership, newStatus);
        ensureAnActiveAdminRemains(tenantId, currentMembership, currentMembership.role(), newStatus);
        membership.updateStatus(newStatus, changedAt);
        Membership updated = membershipRepository.save(membership).toDomain();
        recordMembershipStatusChange(actorUserId, tenantId, currentMembership, updated);
        return updated;
    }

    @Transactional
    public Membership updateMemberRole(
            UUID actorUserId, UUID tenantId, UUID membershipId, MembershipRole newRole, Instant changedAt) {
        Objects.requireNonNull(newRole, "newRole is required");
        Objects.requireNonNull(changedAt, "changedAt is required");
        MembershipJpaEntity membership = lockAuthorizedMembership(
                actorUserId,
                tenantId,
                () -> membershipRepository.findByIdAndTenantIdForUpdate(membershipId, tenantId));
        Membership currentMembership = membership.toDomain();
        rejectChangesToLeftMembership(currentMembership);
        ensureAnActiveAdminRemains(tenantId, currentMembership, newRole, currentMembership.status());
        membership.updateRole(newRole, changedAt);
        Membership updated = membershipRepository.save(membership).toDomain();
        if (currentMembership.role() != updated.role()) {
            auditEventService.record(
                    actorUserId,
                    tenantId,
                    AuditAction.MEMBERSHIP_ROLE_CHANGED,
                    "MEMBERSHIP",
                    updated.id(),
                    false,
                    java.util.Map.of(
                            "previousRole", currentMembership.role().name(),
                            "newRole", updated.role().name()));
        }
        return updated;
    }

    @Transactional
    public Membership updateMemberStatus(
            UUID actorUserId, UUID tenantId, UUID membershipId, MembershipStatus newStatus, Instant changedAt) {
        Objects.requireNonNull(newStatus, "newStatus is required");
        Objects.requireNonNull(changedAt, "changedAt is required");
        if (newStatus == MembershipStatus.LEFT) {
            throw new IllegalArgumentException("The membership status cannot be set to LEFT here");
        }
        MembershipJpaEntity membership = lockAuthorizedMembership(
                actorUserId,
                tenantId,
                () -> membershipRepository.findByIdAndTenantIdForUpdate(membershipId, tenantId));
        Membership currentMembership = membership.toDomain();
        rejectChangesToLeftMembership(currentMembership);
        requireCapacityWhenReactivating(tenantId, currentMembership, newStatus);
        ensureAnActiveAdminRemains(tenantId, currentMembership, currentMembership.role(), newStatus);
        membership.updateStatus(newStatus, changedAt);
        Membership updated = membershipRepository.save(membership).toDomain();
        recordMembershipStatusChange(actorUserId, tenantId, currentMembership, updated);
        return updated;
    }

    private void recordMembershipStatusChange(
            UUID actorUserId, UUID tenantId, Membership previous, Membership updated) {
        if (previous.status() == updated.status()) {
            return;
        }
        AuditAction action = updated.status() == MembershipStatus.SUSPENDED
                ? AuditAction.MEMBER_SUSPENDED
                : AuditAction.MEMBER_REACTIVATED;
        auditEventService.record(
                actorUserId,
                tenantId,
                action,
                "MEMBERSHIP",
                updated.id(),
                false,
                java.util.Map.of("status", updated.status().name()));
    }

    private MembershipJpaEntity lockAuthorizedMembership(
            UUID actorUserId, UUID tenantId, Supplier<Optional<MembershipJpaEntity>> membershipLookup) {
        Objects.requireNonNull(actorUserId, "actorUserId is required");
        Objects.requireNonNull(tenantId, "tenantId is required");
        Tenant lockedTenant = tenantRepository.findByIdForUpdate(tenantId)
                .map(entity -> entity.toDomain())
                .orElseThrow(AccessDeniedDomainException::new);
        if (lockedTenant.status() != TenantStatus.ACTIVE) {
            throw new AccessDeniedDomainException();
        }
        requireActiveTenantAdmin(actorUserId, tenantId);
        return membershipLookup.get().orElseThrow(() -> new EntityNotFoundException("Membership"));
    }

    private void lockActiveTenantAndRequireAdmin(UUID actorUserId, UUID tenantId) {
        Tenant lockedTenant = tenantRepository.findByIdForUpdate(tenantId)
                .map(entity -> entity.toDomain())
                .orElseThrow(AccessDeniedDomainException::new);
        if (lockedTenant.status() != TenantStatus.ACTIVE) {
            throw new AccessDeniedDomainException();
        }
        requireActiveTenantAdmin(actorUserId, tenantId);
    }

    private void requireActiveTenantAdmin(UUID actorUserId, UUID tenantId) {
        if (!userRepository.existsByIdAndStatus(actorUserId, UserStatus.ACTIVE)
                || !membershipRepository.existsByUserIdAndTenantIdAndStatusAndRole(
                        actorUserId, tenantId, MembershipStatus.ACTIVE, MembershipRole.TENANT_ADMIN)) {
            throw new AccessDeniedDomainException();
        }
    }

    private void ensureAnActiveAdminRemains(
            UUID tenantId,
            Membership currentMembership,
            MembershipRole resultingRole,
            MembershipStatus resultingStatus) {
        if (currentMembership.role() == MembershipRole.TENANT_ADMIN
                && currentMembership.status() == MembershipStatus.ACTIVE
                && (resultingRole != MembershipRole.TENANT_ADMIN || resultingStatus != MembershipStatus.ACTIVE)
                && membershipRepository.countByTenantIdAndStatusAndRole(
                                tenantId, MembershipStatus.ACTIVE, MembershipRole.TENANT_ADMIN)
                        <= 1) {
            throw new LastTenantAdminException();
        }
    }

    private void rejectChangesToLeftMembership(Membership membership) {
        if (membership.status() == MembershipStatus.LEFT) {
            throw new MembershipStateConflictException();
        }
    }

    private void requireCapacityWhenReactivating(
            UUID tenantId, Membership currentMembership, MembershipStatus resultingStatus) {
        if (currentMembership.status() != MembershipStatus.ACTIVE
                && resultingStatus == MembershipStatus.ACTIVE) {
            subscriptionQuotaService.requireActiveMemberCapacity(tenantId);
        }
    }

    private static void requireIds(UUID userId, UUID tenantId) {
        Objects.requireNonNull(userId, "userId is required");
        Objects.requireNonNull(tenantId, "tenantId is required");
    }
}
