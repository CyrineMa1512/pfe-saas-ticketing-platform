package com.pfesaas.platform.tenant.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pfesaas.platform.identity.PasswordHash;
import com.pfesaas.platform.identity.User;
import com.pfesaas.platform.identity.UserStatus;
import com.pfesaas.platform.identity.persistence.UserJpaEntity;
import com.pfesaas.platform.identity.persistence.UserRepository;
import com.pfesaas.platform.membership.Membership;
import com.pfesaas.platform.membership.MembershipRole;
import com.pfesaas.platform.membership.MembershipStatus;
import com.pfesaas.platform.membership.persistence.MembershipJpaEntity;
import com.pfesaas.platform.membership.persistence.MembershipRepository;
import com.pfesaas.platform.subscription.BillingInterval;
import com.pfesaas.platform.subscription.OpenTicketQuotaExceededException;
import com.pfesaas.platform.subscription.SubscriptionPlan;
import com.pfesaas.platform.subscription.SubscriptionPlanStatus;
import com.pfesaas.platform.subscription.TenantSubscription;
import com.pfesaas.platform.subscription.TenantSubscriptionStatus;
import com.pfesaas.platform.subscription.persistence.SubscriptionPlanJpaEntity;
import com.pfesaas.platform.subscription.persistence.SubscriptionPlanRepository;
import com.pfesaas.platform.subscription.persistence.TenantSubscriptionJpaEntity;
import com.pfesaas.platform.subscription.persistence.TenantSubscriptionRepository;
import com.pfesaas.platform.ticket.Ticket;
import com.pfesaas.platform.ticket.TicketAssignmentConflictException;
import com.pfesaas.platform.ticket.TicketManagementService;
import com.pfesaas.platform.ticket.TicketPriority;
import com.pfesaas.platform.ticket.TicketStatus;
import com.pfesaas.platform.tenant.Tenant;
import com.pfesaas.platform.tenant.TenantStatus;
import com.pfesaas.platform.tenant.persistence.TenantJpaEntity;
import com.pfesaas.platform.tenant.persistence.TenantRepository;
import com.pfesaas.platform.ticket.persistence.TicketJpaEntity;
import com.pfesaas.platform.ticket.persistence.TicketRepository;
import java.math.BigDecimal;
import java.time.Instant;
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
class TicketConcurrencyIntegrationTest {

    private static final Instant CREATED_AT = Instant.parse("2026-01-01T00:00:00Z");

    @Autowired
    private TicketManagementService ticketManagementService;

    @Autowired
    private TicketRepository ticketRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TenantRepository tenantRepository;

    @Autowired
    private MembershipRepository membershipRepository;

    @Autowired
    private SubscriptionPlanRepository planRepository;

    @Autowired
    private TenantSubscriptionRepository subscriptionRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void concurrentTicketCreationsCannotExceedOpenTicketQuota() throws Exception {
        Fixture fixture = createFixture(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Boolean> first = executor.submit(() -> tryCreate(fixture, ready, start));
            Future<Boolean> second = executor.submit(() -> tryCreate(fixture, ready, start));

            releaseBoth(ready, start);
            assertTrue(first.get(15, TimeUnit.SECONDS) ^ second.get(15, TimeUnit.SECONDS));
            assertEquals(1, countCapacityTickets(fixture.tenant().id()));
        } finally {
            stop(executor, start);
            deleteFixture(fixture);
        }
    }

    @Test
    void concurrentReopeningAndCreationCannotExceedOpenTicketQuota() throws Exception {
        Fixture fixture = createFixture(2);
        UUID resolvedTicketId;
        try {
            setContext(fixture, fixture.userMembership());
            Ticket ticket = ticketManagementService.create(
                    "Resolved seed",
                    "Seed ticket used for a concurrent reopen.",
                    "Access",
                    TicketPriority.LOW);
            resolvedTicketId = ticket.id();
            setContext(fixture, fixture.agentMembership());
            ticketManagementService.changeStatus(resolvedTicketId, TicketStatus.RESOLVED);
            setContext(fixture, fixture.userMembership());
            ticketManagementService.create(
                    "Open seed", "Seed ticket consuming one slot.", "Hardware", TicketPriority.MEDIUM);
        } finally {
            TenantContextHolder.clear();
        }

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Boolean> reopen = executor.submit(() -> tryReopen(fixture, resolvedTicketId, ready, start));
            Future<Boolean> create = executor.submit(() -> tryCreate(fixture, ready, start));

            releaseBoth(ready, start);
            assertTrue(reopen.get(15, TimeUnit.SECONDS) ^ create.get(15, TimeUnit.SECONDS));
            assertEquals(2, countCapacityTickets(fixture.tenant().id()));
        } finally {
            stop(executor, start);
            deleteFixture(fixture);
        }
    }

    @Test
    void concurrentAgentClaimsCannotOverwriteTicketAssignment() throws Exception {
        Fixture fixture = createFixture(1);
        UUID ticketId;
        try {
            setContext(fixture, fixture.userMembership());
            ticketId = ticketManagementService.create(
                    "Unassigned ticket", "Ticket to be claimed concurrently.", "Access", TicketPriority.LOW)
                    .id();
        } finally {
            TenantContextHolder.clear();
        }

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Boolean> first =
                    executor.submit(() -> tryClaim(fixture, fixture.agentMembership(), ticketId, ready, start));
            Future<Boolean> second = executor.submit(
                    () -> tryClaim(fixture, fixture.secondAgentMembership(), ticketId, ready, start));

            releaseBoth(ready, start);
            assertTrue(first.get(15, TimeUnit.SECONDS) ^ second.get(15, TimeUnit.SECONDS));
            Ticket claimedTicket =
                    ticketRepository.findByIdAndTenantId(ticketId, fixture.tenant().id()).orElseThrow().toDomain();
            assertTrue(Set.of(fixture.agentMembership().id(), fixture.secondAgentMembership().id())
                    .contains(claimedTicket.assignedMembershipId()));
        } finally {
            stop(executor, start);
            deleteFixture(fixture);
        }
    }

    private Fixture createFixture(int maxOpenTickets) {
        Instant now = Instant.now();
        UUID userId = UUID.randomUUID();
        UUID agentId = UUID.randomUUID();
        UUID secondAgentId = UUID.randomUUID();
        Tenant tenant = new Tenant(
                UUID.randomUUID(), "Ticket race tenant " + UUID.randomUUID(), TenantStatus.ACTIVE, now, now);
        User user = new User(
                userId,
                UUID.randomUUID() + "@example.test",
                "Concurrent Ticket User",
                new PasswordHash("test-hash"),
                UserStatus.ACTIVE,
                0,
                now,
                now);
        User agent = new User(
                agentId,
                UUID.randomUUID() + "@example.test",
                "Concurrent Ticket Agent",
                new PasswordHash("test-hash"),
                UserStatus.ACTIVE,
                0,
                now,
                now);
        User secondAgent = new User(
                secondAgentId,
                UUID.randomUUID() + "@example.test",
                "Second Concurrent Agent",
                new PasswordHash("test-hash"),
                UserStatus.ACTIVE,
                0,
                now,
                now);
        Membership userMembership = new Membership(
                UUID.randomUUID(),
                userId,
                tenant.id(),
                MembershipRole.USER,
                MembershipStatus.ACTIVE,
                now,
                now);
        Membership agentMembership = new Membership(
                UUID.randomUUID(),
                agentId,
                tenant.id(),
                MembershipRole.AGENT_SUPPORT,
                MembershipStatus.ACTIVE,
                now,
                now);
        Membership secondAgentMembership = new Membership(
                UUID.randomUUID(),
                secondAgentId,
                tenant.id(),
                MembershipRole.AGENT_SUPPORT,
                MembershipStatus.ACTIVE,
                now,
                now);
        SubscriptionPlan plan = new SubscriptionPlan(
                UUID.randomUUID(),
                "Concurrent ticket plan " + UUID.randomUUID(),
                "Plan used by ticket concurrency tests",
                BigDecimal.ZERO,
                "USD",
                BillingInterval.MONTHLY,
                maxOpenTickets,
                10,
                Set.of(),
                SubscriptionPlanStatus.ACTIVE,
                now,
                now);
        TenantSubscription subscription = new TenantSubscription(
                UUID.randomUUID(),
                tenant.id(),
                plan.id(),
                TenantSubscriptionStatus.ACTIVE,
                now.minusSeconds(30),
                null,
                now,
                now);

        userRepository.save(UserJpaEntity.fromDomain(user));
        userRepository.saveAndFlush(UserJpaEntity.fromDomain(agent));
        userRepository.saveAndFlush(UserJpaEntity.fromDomain(secondAgent));
        tenantRepository.saveAndFlush(TenantJpaEntity.fromDomain(tenant));
        membershipRepository.save(MembershipJpaEntity.fromDomain(userMembership));
        membershipRepository.saveAndFlush(MembershipJpaEntity.fromDomain(agentMembership));
        membershipRepository.saveAndFlush(MembershipJpaEntity.fromDomain(secondAgentMembership));
        planRepository.saveAndFlush(SubscriptionPlanJpaEntity.fromDomain(plan, Set.of()));
        subscriptionRepository.saveAndFlush(TenantSubscriptionJpaEntity.fromDomain(subscription));
        return new Fixture(tenant, userMembership, agentMembership, secondAgentMembership, plan.id());
    }

    private boolean tryCreate(Fixture fixture, CountDownLatch ready, CountDownLatch start)
            throws InterruptedException {
        awaitStart(ready, start);
        setContext(fixture, fixture.userMembership());
        try {
            ticketManagementService.create(
                    "Concurrent ticket",
                    "A concurrently submitted support request.",
                    "Access",
                    TicketPriority.MEDIUM);
            return true;
        } catch (OpenTicketQuotaExceededException exception) {
            return false;
        } finally {
            TenantContextHolder.clear();
        }
    }

    private boolean tryReopen(
            Fixture fixture, UUID ticketId, CountDownLatch ready, CountDownLatch start)
            throws InterruptedException {
        awaitStart(ready, start);
        setContext(fixture, fixture.userMembership());
        try {
            ticketManagementService.changeStatus(ticketId, TicketStatus.OPEN);
            return true;
        } catch (OpenTicketQuotaExceededException exception) {
            return false;
        } finally {
            TenantContextHolder.clear();
        }
    }

    private boolean tryClaim(
            Fixture fixture,
            Membership agentMembership,
            UUID ticketId,
            CountDownLatch ready,
            CountDownLatch start) throws InterruptedException {
        awaitStart(ready, start);
        setContext(fixture, agentMembership);
        try {
            ticketManagementService.claim(ticketId);
            return true;
        } catch (TicketAssignmentConflictException exception) {
            return false;
        } finally {
            TenantContextHolder.clear();
        }
    }

    private void setContext(Fixture fixture, Membership membership) {
        TenantContextHolder.setContext(new TenantContext(
                fixture.tenant().id(),
                membership.userId(),
                membership.role(),
                TenantStatus.ACTIVE));
    }

    private long countCapacityTickets(UUID tenantId) {
        return ticketRepository.countByTenantIdAndStatusIn(
                tenantId, List.of(TicketStatus.OPEN, TicketStatus.IN_PROGRESS));
    }

    private void releaseBoth(CountDownLatch ready, CountDownLatch start) throws InterruptedException {
        assertTrue(ready.await(5, TimeUnit.SECONDS));
        start.countDown();
    }

    private void awaitStart(CountDownLatch ready, CountDownLatch start) throws InterruptedException {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Concurrent test did not release its start gate");
        }
    }

    private void stop(ExecutorService executor, CountDownLatch start) throws InterruptedException {
        start.countDown();
        executor.shutdownNow();
        executor.awaitTermination(5, TimeUnit.SECONDS);
    }

    private void deleteFixture(Fixture fixture) {
        jdbcTemplate.update("DELETE FROM notifications WHERE tenant_id = ?", fixture.tenant().id());
        jdbcTemplate.update("DELETE FROM audit_events WHERE tenant_id = ?", fixture.tenant().id());
        ticketRepository.deleteAll(ticketRepository.findAllByTenantId(fixture.tenant().id()));
        subscriptionRepository.deleteAll(
                subscriptionRepository.findAllByTenantIdOrderByCreatedAtAscIdAsc(fixture.tenant().id()));
        membershipRepository.deleteAllById(
                List.of(
                        fixture.userMembership().id(),
                        fixture.agentMembership().id(),
                        fixture.secondAgentMembership().id()));
        userRepository.deleteAllById(
                List.of(
                        fixture.userMembership().userId(),
                        fixture.agentMembership().userId(),
                        fixture.secondAgentMembership().userId()));
        tenantRepository.deleteById(fixture.tenant().id());
        planRepository.deleteById(fixture.planId());
    }

    private record Fixture(
            Tenant tenant,
            Membership userMembership,
            Membership agentMembership,
            Membership secondAgentMembership,
            UUID planId) {
    }
}
