package com.pfesaas.platform.subscription;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pfesaas.platform.subscription.persistence.SubscriptionPlanJpaEntity;
import com.pfesaas.platform.subscription.persistence.SubscriptionPlanRepository;
import com.pfesaas.platform.subscription.persistence.TenantSubscriptionJpaEntity;
import com.pfesaas.platform.subscription.persistence.TenantSubscriptionRepository;
import com.pfesaas.platform.tenant.Tenant;
import com.pfesaas.platform.tenant.TenantStatus;
import com.pfesaas.platform.tenant.persistence.TenantJpaEntity;
import com.pfesaas.platform.tenant.persistence.TenantRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

@EnabledIfEnvironmentVariable(named = "RUN_DATABASE_MIGRATION_TESTS", matches = "true")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@Transactional
class OpenTicketQuotaIntegrationTest {

    private static final Instant CREATED_AT = Instant.parse("2026-01-01T00:00:00Z");

    @Autowired
    private OpenTicketQuotaService openTicketQuotaService;

    @Autowired
    private TenantRepository tenantRepository;

    @Autowired
    private SubscriptionPlanRepository planRepository;

    @Autowired
    private TenantSubscriptionRepository subscriptionRepository;

    @MockitoBean
    private OpenTicketCountProvider countProvider;

    private UUID tenantId;

    @BeforeEach
    void createTenantWithActivePlan() {
        tenantId = UUID.randomUUID();
        Tenant tenant = new Tenant(
                tenantId, "Ticket quota organization " + tenantId, TenantStatus.ACTIVE, CREATED_AT, CREATED_AT);
        tenantRepository.saveAndFlush(TenantJpaEntity.fromDomain(tenant));

        Instant now = Instant.now();
        SubscriptionPlan plan = new SubscriptionPlan(
                UUID.randomUUID(),
                "Ticket quota plan " + tenantId,
                "PostgreSQL-backed ticket quota fixture",
                BigDecimal.ZERO,
                "USD",
                BillingInterval.MONTHLY,
                3,
                10,
                Set.of(),
                SubscriptionPlanStatus.ACTIVE,
                CREATED_AT,
                CREATED_AT);
        planRepository.saveAndFlush(SubscriptionPlanJpaEntity.fromDomain(plan, Set.of()));
        TenantSubscription subscription = new TenantSubscription(
                UUID.randomUUID(),
                tenantId,
                plan.id(),
                TenantSubscriptionStatus.ACTIVE,
                now.minusSeconds(60),
                null,
                CREATED_AT,
                CREATED_AT);
        subscriptionRepository.saveAndFlush(TenantSubscriptionJpaEntity.fromDomain(subscription));
    }

    @Test
    void allowsTicketCreationWhenOpenTicketsAreBelowTheLimit() {
        when(countProvider.countOpenTickets(tenantId)).thenReturn(2L);

        assertDoesNotThrow(() -> openTicketQuotaService.requireAvailableOpenTicketCapacity(tenantId));

        verify(countProvider).countOpenTickets(tenantId);
    }

    @Test
    void rejectsTicketCreationWhenOpenTicketLimitIsReached() {
        when(countProvider.countOpenTickets(tenantId)).thenReturn(3L);

        assertThrows(
                OpenTicketQuotaExceededException.class,
                () -> openTicketQuotaService.requireAvailableOpenTicketCapacity(tenantId));
    }

    @Test
    void reopeningChecksCapacityBeforeAllowingTheTransition() {
        when(countProvider.countOpenTickets(tenantId)).thenReturn(3L);

        assertThrows(
                OpenTicketQuotaExceededException.class,
                () -> openTicketQuotaService.requireOpenTicketCapacityForReopening(tenantId));
    }

    @Test
    void allowsCapacityWhenProviderExcludesResolvedAndClosedTickets() {
        when(countProvider.countOpenTickets(tenantId)).thenReturn(0L);

        assertDoesNotThrow(() -> openTicketQuotaService.requireAvailableOpenTicketCapacity(tenantId));
    }
}
