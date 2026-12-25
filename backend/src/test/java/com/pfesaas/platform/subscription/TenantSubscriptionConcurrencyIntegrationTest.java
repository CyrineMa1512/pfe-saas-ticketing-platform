package com.pfesaas.platform.subscription;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pfesaas.platform.identity.PasswordHash;
import com.pfesaas.platform.identity.PlatformRole;
import com.pfesaas.platform.identity.PlatformRoleAssignment;
import com.pfesaas.platform.identity.User;
import com.pfesaas.platform.identity.UserStatus;
import com.pfesaas.platform.identity.persistence.PlatformRoleAssignmentId;
import com.pfesaas.platform.identity.persistence.PlatformRoleAssignmentJpaEntity;
import com.pfesaas.platform.identity.persistence.PlatformRoleAssignmentRepository;
import com.pfesaas.platform.identity.persistence.UserJpaEntity;
import com.pfesaas.platform.identity.persistence.UserRepository;
import com.pfesaas.platform.subscription.persistence.SubscriptionPlanJpaEntity;
import com.pfesaas.platform.subscription.persistence.SubscriptionPlanRepository;
import com.pfesaas.platform.subscription.persistence.TenantSubscriptionRepository;
import com.pfesaas.platform.tenant.Tenant;
import com.pfesaas.platform.tenant.TenantStatus;
import com.pfesaas.platform.tenant.persistence.TenantJpaEntity;
import com.pfesaas.platform.tenant.persistence.TenantRepository;
import java.math.BigDecimal;
import java.time.Instant;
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
class TenantSubscriptionConcurrencyIntegrationTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    @Autowired
    private TenantSubscriptionManagementService subscriptionManagementService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PlatformRoleAssignmentRepository platformRoleAssignmentRepository;

    @Autowired
    private TenantRepository tenantRepository;

    @Autowired
    private SubscriptionPlanRepository planRepository;

    @Autowired
    private TenantSubscriptionRepository subscriptionRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void simultaneousCreationsCannotLeaveTwoActiveSubscriptionsForOneTenant() throws Exception {
        User superAdmin = new User(
                UUID.randomUUID(),
                UUID.randomUUID() + "@example.test",
                "Concurrent Subscription Admin",
                new PasswordHash("test-hash"),
                UserStatus.ACTIVE,
                0,
                NOW,
                NOW);
        Tenant tenant =
                new Tenant(UUID.randomUUID(), "Concurrent subscription tenant", TenantStatus.ACTIVE, NOW, NOW);
        SubscriptionPlan plan = new SubscriptionPlan(
                UUID.randomUUID(),
                "Concurrent plan",
                "Concurrent plan description",
                new BigDecimal("39.99"),
                "EUR",
                BillingInterval.MONTHLY,
                100,
                20,
                Set.of(),
                SubscriptionPlanStatus.ACTIVE,
                NOW,
                NOW);
        userRepository.saveAndFlush(UserJpaEntity.fromDomain(superAdmin));
        platformRoleAssignmentRepository.saveAndFlush(PlatformRoleAssignmentJpaEntity.fromDomain(
                new PlatformRoleAssignment(superAdmin.id(), PlatformRole.SUPER_ADMIN, NOW)));
        tenantRepository.saveAndFlush(TenantJpaEntity.fromDomain(tenant));
        planRepository.saveAndFlush(SubscriptionPlanJpaEntity.fromDomain(plan, Set.of()));

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Boolean> first = executor.submit(() -> tryCreate(superAdmin.id(), tenant.id(), plan.id(), ready, start));
            Future<Boolean> second = executor.submit(() -> tryCreate(superAdmin.id(), tenant.id(), plan.id(), ready, start));

            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            boolean firstSucceeded = first.get(15, TimeUnit.SECONDS);
            boolean secondSucceeded = second.get(15, TimeUnit.SECONDS);

            assertTrue(firstSucceeded ^ secondSucceeded);
            assertEquals(
                    1,
                    subscriptionRepository.findAllByTenantIdOrderByCreatedAtAscIdAsc(tenant.id()).stream()
                            .filter(subscription -> subscription.toDomain().status()
                                    == TenantSubscriptionStatus.ACTIVE)
                            .count());
        } finally {
            start.countDown();
            executor.shutdownNow();
            executor.awaitTermination(5, TimeUnit.SECONDS);
            jdbcTemplate.update("DELETE FROM audit_events WHERE tenant_id = ?", tenant.id());
            subscriptionRepository.deleteAll(subscriptionRepository.findAllByTenantIdOrderByCreatedAtAscIdAsc(
                    tenant.id()));
            planRepository.deleteById(plan.id());
            tenantRepository.deleteById(tenant.id());
            platformRoleAssignmentRepository.deleteById(
                    new PlatformRoleAssignmentId(superAdmin.id(), PlatformRole.SUPER_ADMIN));
            userRepository.deleteById(superAdmin.id());
        }
    }

    private boolean tryCreate(
            UUID actorUserId, UUID tenantId, UUID planId, CountDownLatch ready, CountDownLatch start)
            throws InterruptedException {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Concurrent test did not release its start gate");
        }
        try {
            subscriptionManagementService.create(
                    actorUserId, tenantId, planId, Instant.now().minusSeconds(1), null);
            return true;
        } catch (ActiveSubscriptionConflictException exception) {
            return false;
        }
    }
}
