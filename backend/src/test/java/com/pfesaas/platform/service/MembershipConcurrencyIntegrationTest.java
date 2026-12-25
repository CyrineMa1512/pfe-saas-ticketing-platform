package com.pfesaas.platform.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pfesaas.platform.identity.PasswordHash;
import com.pfesaas.platform.identity.PlatformRole;
import com.pfesaas.platform.identity.PlatformRoleAssignment;
import com.pfesaas.platform.identity.User;
import com.pfesaas.platform.identity.UserStatus;
import com.pfesaas.platform.identity.persistence.PlatformRoleAssignmentJpaEntity;
import com.pfesaas.platform.identity.persistence.PlatformRoleAssignmentRepository;
import com.pfesaas.platform.identity.persistence.UserJpaEntity;
import com.pfesaas.platform.identity.persistence.UserRepository;
import com.pfesaas.platform.membership.DuplicateMembershipException;
import com.pfesaas.platform.membership.Membership;
import com.pfesaas.platform.membership.MembershipRole;
import com.pfesaas.platform.membership.MembershipService;
import com.pfesaas.platform.membership.MembershipStatus;
import com.pfesaas.platform.membership.persistence.MembershipJpaEntity;
import com.pfesaas.platform.membership.persistence.MembershipRepository;
import com.pfesaas.platform.subscription.ActiveMemberQuotaExceededException;
import com.pfesaas.platform.subscription.BillingInterval;
import com.pfesaas.platform.subscription.SubscriptionPlan;
import com.pfesaas.platform.subscription.SubscriptionPlanStatus;
import com.pfesaas.platform.subscription.TenantSubscription;
import com.pfesaas.platform.subscription.TenantSubscriptionStatus;
import com.pfesaas.platform.subscription.persistence.SubscriptionPlanJpaEntity;
import com.pfesaas.platform.subscription.persistence.SubscriptionPlanRepository;
import com.pfesaas.platform.subscription.persistence.TenantSubscriptionJpaEntity;
import com.pfesaas.platform.subscription.persistence.TenantSubscriptionRepository;
import com.pfesaas.platform.shared.exception.AccessDeniedDomainException;
import com.pfesaas.platform.tenant.Tenant;
import com.pfesaas.platform.tenant.TenantStatus;
import com.pfesaas.platform.tenant.TenantService;
import com.pfesaas.platform.tenant.persistence.TenantJpaEntity;
import com.pfesaas.platform.tenant.persistence.TenantRepository;
import java.time.Instant;
import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.boot.test.context.SpringBootTest;

@EnabledIfEnvironmentVariable(named = "RUN_DATABASE_MIGRATION_TESTS", matches = "true")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class MembershipConcurrencyIntegrationTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    @Autowired
    private MembershipService membershipService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TenantRepository tenantRepository;

    @Autowired
    private MembershipRepository membershipRepository;

    @Autowired
    private PlatformRoleAssignmentRepository platformRoleAssignmentRepository;

    @Autowired
    private SubscriptionPlanRepository subscriptionPlanRepository;

    @Autowired
    private TenantSubscriptionRepository tenantSubscriptionRepository;

    @Autowired
    private TenantService tenantService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void simultaneousAddsCannotCreateDuplicateMembershipsForOneTenant() throws Exception {
        User firstAdmin = newUser();
        User secondAdmin = newUser();
        User target = newUser();
        Tenant tenant = new Tenant(UUID.randomUUID(), "Concurrent membership organization", TenantStatus.ACTIVE, NOW, NOW);
        Membership firstMembership = newMembership(firstAdmin.id(), tenant.id());
        Membership secondMembership = newMembership(secondAdmin.id(), tenant.id());
        SubscriptionPlan plan = createPlan(10);

        userRepository.save(UserJpaEntity.fromDomain(firstAdmin));
        userRepository.save(UserJpaEntity.fromDomain(secondAdmin));
        userRepository.saveAndFlush(UserJpaEntity.fromDomain(target));
        tenantRepository.saveAndFlush(TenantJpaEntity.fromDomain(tenant));
        subscriptionPlanRepository.saveAndFlush(SubscriptionPlanJpaEntity.fromDomain(plan, Set.of()));
        saveActiveSubscription(tenant.id(), plan.id());
        membershipRepository.save(MembershipJpaEntity.fromDomain(firstMembership));
        membershipRepository.saveAndFlush(MembershipJpaEntity.fromDomain(secondMembership));

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Boolean> firstAttempt = executor.submit(() -> tryAddMember(
                    firstAdmin.id(), target.id(), tenant.id(), ready, start));
            Future<Boolean> secondAttempt = executor.submit(() -> tryAddMember(
                    secondAdmin.id(), target.id(), tenant.id(), ready, start));

            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            boolean firstSucceeded = firstAttempt.get(15, TimeUnit.SECONDS);
            boolean secondSucceeded = secondAttempt.get(15, TimeUnit.SECONDS);

            assertTrue(firstSucceeded ^ secondSucceeded);
            assertEquals(
                    MembershipStatus.ACTIVE,
                    membershipRepository.findByUserIdAndTenantId(target.id(), tenant.id())
                            .orElseThrow()
                            .toDomain()
                            .status());
        } finally {
            start.countDown();
            executor.shutdownNow();
            executor.awaitTermination(5, TimeUnit.SECONDS);
            jdbcTemplate.update("DELETE FROM audit_events WHERE tenant_id = ?", tenant.id());
            membershipRepository.findByUserIdAndTenantId(target.id(), tenant.id())
                    .ifPresent(value -> membershipRepository.deleteById(value.toDomain().id()));
            membershipRepository.deleteAllById(List.of(firstMembership.id(), secondMembership.id()));
            deleteTenantSubscription(tenant.id());
            userRepository.deleteAllById(List.of(firstAdmin.id(), secondAdmin.id(), target.id()));
            tenantRepository.deleteById(tenant.id());
            subscriptionPlanRepository.deleteById(plan.id());
        }
    }

    @Test
    void simultaneousMemberAddsCannotExceedTheActiveMemberQuota() throws Exception {
        User firstAdmin = newUser();
        User secondAdmin = newUser();
        User firstCandidate = newUser();
        User secondCandidate = newUser();
        Tenant tenant = new Tenant(UUID.randomUUID(), "Quota race organization", TenantStatus.ACTIVE, NOW, NOW);
        Membership firstMembership = newMembership(firstAdmin.id(), tenant.id());
        Membership secondMembership = newMembership(secondAdmin.id(), tenant.id());
        SubscriptionPlan plan = createPlan(3);

        userRepository.save(UserJpaEntity.fromDomain(firstAdmin));
        userRepository.save(UserJpaEntity.fromDomain(secondAdmin));
        userRepository.save(UserJpaEntity.fromDomain(firstCandidate));
        userRepository.saveAndFlush(UserJpaEntity.fromDomain(secondCandidate));
        tenantRepository.saveAndFlush(TenantJpaEntity.fromDomain(tenant));
        subscriptionPlanRepository.saveAndFlush(SubscriptionPlanJpaEntity.fromDomain(plan, Set.of()));
        saveActiveSubscription(tenant.id(), plan.id());
        membershipRepository.save(MembershipJpaEntity.fromDomain(firstMembership));
        membershipRepository.saveAndFlush(MembershipJpaEntity.fromDomain(secondMembership));

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Boolean> firstAttempt = executor.submit(() -> tryAddMemberWithinQuota(
                    firstAdmin.id(), firstCandidate.id(), tenant.id(), ready, start));
            Future<Boolean> secondAttempt = executor.submit(() -> tryAddMemberWithinQuota(
                    secondAdmin.id(), secondCandidate.id(), tenant.id(), ready, start));

            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            boolean firstSucceeded = firstAttempt.get(15, TimeUnit.SECONDS);
            boolean secondSucceeded = secondAttempt.get(15, TimeUnit.SECONDS);

            assertTrue(firstSucceeded ^ secondSucceeded);
            assertEquals(
                    3,
                    membershipRepository.countByTenantIdAndStatus(tenant.id(), MembershipStatus.ACTIVE));
        } finally {
            start.countDown();
            executor.shutdownNow();
            executor.awaitTermination(5, TimeUnit.SECONDS);
            jdbcTemplate.update("DELETE FROM audit_events WHERE tenant_id = ?", tenant.id());
            membershipRepository.findByUserIdAndTenantId(firstCandidate.id(), tenant.id())
                    .ifPresent(value -> membershipRepository.deleteById(value.toDomain().id()));
            membershipRepository.findByUserIdAndTenantId(secondCandidate.id(), tenant.id())
                    .ifPresent(value -> membershipRepository.deleteById(value.toDomain().id()));
            membershipRepository.deleteAllById(List.of(firstMembership.id(), secondMembership.id()));
            deleteTenantSubscription(tenant.id());
            userRepository.deleteAllById(
                    List.of(firstAdmin.id(), secondAdmin.id(), firstCandidate.id(), secondCandidate.id()));
            tenantRepository.deleteById(tenant.id());
            subscriptionPlanRepository.deleteById(plan.id());
        }
    }

    @Test
    void simultaneousAdminRemovalsCannotLeaveTenantWithoutAnActiveAdmin() throws Exception {
        User firstAdmin = newUser();
        User secondAdmin = newUser();
        Tenant tenant = new Tenant(UUID.randomUUID(), "Concurrent organization", TenantStatus.ACTIVE, NOW, NOW);
        Membership firstMembership = newMembership(firstAdmin.id(), tenant.id());
        Membership secondMembership = newMembership(secondAdmin.id(), tenant.id());

        userRepository.save(UserJpaEntity.fromDomain(firstAdmin));
        userRepository.saveAndFlush(UserJpaEntity.fromDomain(secondAdmin));
        tenantRepository.saveAndFlush(TenantJpaEntity.fromDomain(tenant));
        membershipRepository.save(MembershipJpaEntity.fromDomain(firstMembership));
        membershipRepository.saveAndFlush(MembershipJpaEntity.fromDomain(secondMembership));

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Boolean> firstAttempt = executor.submit(() -> trySuspendOtherAdmin(
                    firstAdmin.id(), secondAdmin.id(), tenant.id(), ready, start));
            Future<Boolean> secondAttempt = executor.submit(() -> trySuspendOtherAdmin(
                    secondAdmin.id(), firstAdmin.id(), tenant.id(), ready, start));

            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            boolean firstSucceeded = firstAttempt.get(15, TimeUnit.SECONDS);
            boolean secondSucceeded = secondAttempt.get(15, TimeUnit.SECONDS);

            assertTrue(firstSucceeded ^ secondSucceeded);
            assertEquals(
                    1,
                    membershipRepository.countByTenantIdAndStatusAndRole(
                            tenant.id(), MembershipStatus.ACTIVE, MembershipRole.TENANT_ADMIN));
        } finally {
            start.countDown();
            executor.shutdownNow();
            executor.awaitTermination(5, TimeUnit.SECONDS);
            jdbcTemplate.update("DELETE FROM audit_events WHERE tenant_id = ?", tenant.id());
            membershipRepository.deleteAllById(List.of(firstMembership.id(), secondMembership.id()));
            userRepository.deleteAllById(List.of(firstAdmin.id(), secondAdmin.id()));
            tenantRepository.deleteById(tenant.id());
        }
    }

    @Test
    void simultaneousAdminSuspensionAndDemotionCannotRemoveAllActiveAdmins() throws Exception {
        User firstAdmin = newUser();
        User secondAdmin = newUser();
        Tenant tenant = new Tenant(UUID.randomUUID(), "Concurrent role organization", TenantStatus.ACTIVE, NOW, NOW);
        Membership firstMembership = newMembership(firstAdmin.id(), tenant.id());
        Membership secondMembership = newMembership(secondAdmin.id(), tenant.id());

        userRepository.save(UserJpaEntity.fromDomain(firstAdmin));
        userRepository.saveAndFlush(UserJpaEntity.fromDomain(secondAdmin));
        tenantRepository.saveAndFlush(TenantJpaEntity.fromDomain(tenant));
        membershipRepository.save(MembershipJpaEntity.fromDomain(firstMembership));
        membershipRepository.saveAndFlush(MembershipJpaEntity.fromDomain(secondMembership));

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Boolean> suspensionAttempt = executor.submit(() -> trySuspendOtherAdmin(
                    firstAdmin.id(), secondAdmin.id(), tenant.id(), ready, start));
            Future<Boolean> demotionAttempt = executor.submit(() -> tryDemoteOtherAdmin(
                    secondAdmin.id(), firstMembership.id(), tenant.id(), ready, start));

            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            boolean suspensionSucceeded = suspensionAttempt.get(15, TimeUnit.SECONDS);
            boolean demotionSucceeded = demotionAttempt.get(15, TimeUnit.SECONDS);
            assertTrue(suspensionSucceeded || demotionSucceeded);
            assertEquals(
                    1,
                    membershipRepository.countByTenantIdAndStatusAndRole(
                            tenant.id(), MembershipStatus.ACTIVE, MembershipRole.TENANT_ADMIN));
        } finally {
            start.countDown();
            executor.shutdownNow();
            executor.awaitTermination(5, TimeUnit.SECONDS);
            jdbcTemplate.update("DELETE FROM audit_events WHERE tenant_id = ?", tenant.id());
            membershipRepository.deleteAllById(List.of(firstMembership.id(), secondMembership.id()));
            userRepository.deleteAllById(List.of(firstAdmin.id(), secondAdmin.id()));
            tenantRepository.deleteById(tenant.id());
        }
    }

    @Test
    void tenantSuspensionSerializesWithMembershipUpdates() throws Exception {
        User administrator = newUser();
        User member = newUser();
        User superAdmin = newUser();
        Tenant tenant = new Tenant(UUID.randomUUID(), "Suspension race organization", TenantStatus.ACTIVE, NOW, NOW);
        Membership adminMembership = newMembership(administrator.id(), tenant.id());
        Membership targetMembership = new Membership(
                UUID.randomUUID(),
                member.id(),
                tenant.id(),
                MembershipRole.USER,
                MembershipStatus.ACTIVE,
                NOW,
                NOW);

        userRepository.save(UserJpaEntity.fromDomain(administrator));
        userRepository.save(UserJpaEntity.fromDomain(member));
        userRepository.saveAndFlush(UserJpaEntity.fromDomain(superAdmin));
        tenantRepository.saveAndFlush(TenantJpaEntity.fromDomain(tenant));
        membershipRepository.save(MembershipJpaEntity.fromDomain(adminMembership));
        membershipRepository.saveAndFlush(MembershipJpaEntity.fromDomain(targetMembership));
        PlatformRoleAssignment platformRoleAssignment =
                new PlatformRoleAssignment(superAdmin.id(), PlatformRole.SUPER_ADMIN, NOW);
        platformRoleAssignmentRepository.saveAndFlush(
                PlatformRoleAssignmentJpaEntity.fromDomain(platformRoleAssignment));

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Boolean> suspensionAttempt = executor.submit(() -> trySuspendTenant(
                    superAdmin.id(), tenant.id(), ready, start));
            Future<Boolean> membershipAttempt = executor.submit(() -> trySuspendMember(
                    administrator.id(), member.id(), tenant.id(), ready, start));

            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            assertTrue(suspensionAttempt.get(15, TimeUnit.SECONDS));
            boolean membershipUpdateSucceeded = membershipAttempt.get(15, TimeUnit.SECONDS);

            assertEquals(TenantStatus.SUSPENDED, tenantService.getTenant(tenant.id()).status());
            assertEquals(
                    membershipUpdateSucceeded ? MembershipStatus.SUSPENDED : MembershipStatus.ACTIVE,
                    membershipRepository.findByUserIdAndTenantId(member.id(), tenant.id())
                            .orElseThrow()
                            .toDomain()
                            .status());
        } finally {
            start.countDown();
            executor.shutdownNow();
            executor.awaitTermination(5, TimeUnit.SECONDS);
            jdbcTemplate.update("DELETE FROM audit_events WHERE tenant_id = ?", tenant.id());
            platformRoleAssignmentRepository.deleteById(
                    new com.pfesaas.platform.identity.persistence.PlatformRoleAssignmentId(
                            superAdmin.id(), PlatformRole.SUPER_ADMIN));
            membershipRepository.deleteAllById(List.of(adminMembership.id(), targetMembership.id()));
            userRepository.deleteAllById(List.of(administrator.id(), member.id(), superAdmin.id()));
            tenantRepository.deleteById(tenant.id());
        }
    }

    private boolean trySuspendTenant(
            UUID superAdminId, UUID tenantId, CountDownLatch ready, CountDownLatch start)
            throws InterruptedException {
        awaitStart(ready, start);
        tenantService.updateStatus(superAdminId, tenantId, TenantStatus.SUSPENDED, NOW.plusSeconds(1));
        return true;
    }

    private boolean trySuspendMember(
            UUID administratorId,
            UUID memberId,
            UUID tenantId,
            CountDownLatch ready,
            CountDownLatch start) throws InterruptedException {
        awaitStart(ready, start);
        try {
            membershipService.updateStatus(
                    administratorId, memberId, tenantId, MembershipStatus.SUSPENDED, NOW.plusSeconds(1));
            return true;
        } catch (AccessDeniedDomainException exception) {
            return false;
        }
    }

    private void awaitStart(CountDownLatch ready, CountDownLatch start) throws InterruptedException {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Concurrent test did not release its start gate");
        }
    }

    private boolean trySuspendOtherAdmin(
            UUID actorUserId,
            UUID targetUserId,
            UUID tenantId,
            CountDownLatch ready,
            CountDownLatch start) throws InterruptedException {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Concurrent test did not release its start gate");
        }
        try {
            membershipService.updateStatus(
                    actorUserId, targetUserId, tenantId, MembershipStatus.SUSPENDED, NOW.plusSeconds(1));
            return true;
        } catch (AccessDeniedDomainException exception) {
            return false;
        }
    }

    private boolean tryDemoteOtherAdmin(
            UUID actorUserId, UUID targetMembershipId, UUID tenantId, CountDownLatch ready, CountDownLatch start)
            throws InterruptedException {
        awaitStart(ready, start);
        try {
            membershipService.updateMemberRole(
                    actorUserId,
                    tenantId,
                    targetMembershipId,
                    MembershipRole.USER,
                    NOW.plusSeconds(1));
            return true;
        } catch (AccessDeniedDomainException exception) {
            return false;
        }
    }

    private boolean tryAddMember(
            UUID actorUserId, UUID targetUserId, UUID tenantId, CountDownLatch ready, CountDownLatch start)
            throws InterruptedException {
        awaitStart(ready, start);
        try {
            membershipService.addMember(
                    actorUserId,
                    targetUserId,
                    tenantId,
                    MembershipRole.USER,
                    NOW.plusSeconds(1));
            return true;
        } catch (DuplicateMembershipException exception) {
            return false;
        }
    }

    private boolean tryAddMemberWithinQuota(
            UUID actorUserId, UUID targetUserId, UUID tenantId, CountDownLatch ready, CountDownLatch start)
            throws InterruptedException {
        awaitStart(ready, start);
        try {
            membershipService.addMember(
                    actorUserId, targetUserId, tenantId, MembershipRole.USER, NOW.plusSeconds(1));
            return true;
        } catch (ActiveMemberQuotaExceededException exception) {
            return false;
        }
    }

    private SubscriptionPlan createPlan(int maxActiveMembers) {
        return new SubscriptionPlan(
                UUID.randomUUID(),
                "Concurrency test plan " + UUID.randomUUID(),
                "Plan used by membership concurrency tests",
                BigDecimal.ZERO,
                "USD",
                BillingInterval.MONTHLY,
                100,
                maxActiveMembers,
                Set.of(),
                SubscriptionPlanStatus.ACTIVE,
                NOW,
                NOW);
    }

    private void saveActiveSubscription(UUID tenantId, UUID planId) {
        Instant now = Instant.now();
        TenantSubscription subscription = new TenantSubscription(
                UUID.randomUUID(),
                tenantId,
                planId,
                TenantSubscriptionStatus.ACTIVE,
                now.minusSeconds(60),
                null,
                now,
                now);
        tenantSubscriptionRepository.saveAndFlush(TenantSubscriptionJpaEntity.fromDomain(subscription));
    }

    private void deleteTenantSubscription(UUID tenantId) {
        tenantSubscriptionRepository.deleteAll(
                tenantSubscriptionRepository.findAllByTenantIdOrderByCreatedAtAscIdAsc(tenantId));
    }

    private static User newUser() {
        return new User(
                UUID.randomUUID(),
                UUID.randomUUID() + "@example.test",
                "Concurrent Admin",
                new PasswordHash("test-hash"),
                UserStatus.ACTIVE,
                0,
                NOW,
                NOW);
    }

    private static Membership newMembership(UUID userId, UUID tenantId) {
        return new Membership(
                UUID.randomUUID(),
                userId,
                tenantId,
                MembershipRole.TENANT_ADMIN,
                MembershipStatus.ACTIVE,
                NOW,
                NOW);
    }
}
