package com.pfesaas.platform.subscription.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pfesaas.platform.identity.PasswordHash;
import com.pfesaas.platform.identity.PlatformRole;
import com.pfesaas.platform.identity.PlatformRoleAssignment;
import com.pfesaas.platform.identity.User;
import com.pfesaas.platform.identity.UserStatus;
import com.pfesaas.platform.identity.auth.api.LoginRequest;
import com.pfesaas.platform.identity.persistence.PlatformRoleAssignmentJpaEntity;
import com.pfesaas.platform.identity.persistence.PlatformRoleAssignmentRepository;
import com.pfesaas.platform.identity.persistence.UserJpaEntity;
import com.pfesaas.platform.identity.persistence.UserRepository;
import com.pfesaas.platform.membership.Membership;
import com.pfesaas.platform.membership.MembershipRole;
import com.pfesaas.platform.membership.MembershipStatus;
import com.pfesaas.platform.membership.persistence.MembershipJpaEntity;
import com.pfesaas.platform.membership.persistence.MembershipRepository;
import com.pfesaas.platform.subscription.BillingInterval;
import com.pfesaas.platform.subscription.SubscriptionPlan;
import com.pfesaas.platform.subscription.SubscriptionPlanStatus;
import com.pfesaas.platform.subscription.TenantSubscription;
import com.pfesaas.platform.subscription.TenantSubscriptionStatus;
import com.pfesaas.platform.subscription.persistence.SubscriptionPlanJpaEntity;
import com.pfesaas.platform.subscription.persistence.SubscriptionPlanRepository;
import com.pfesaas.platform.subscription.persistence.TenantSubscriptionJpaEntity;
import com.pfesaas.platform.subscription.persistence.TenantSubscriptionRepository;
import com.pfesaas.platform.tenant.Tenant;
import com.pfesaas.platform.tenant.TenantStatus;
import com.pfesaas.platform.tenant.persistence.TenantJpaEntity;
import com.pfesaas.platform.tenant.persistence.TenantRepository;
import jakarta.servlet.http.Cookie;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

@EnabledIfEnvironmentVariable(named = "RUN_DATABASE_MIGRATION_TESTS", matches = "true")
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TenantSubscriptionManagementIntegrationTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");
    private static final String PASSWORD = "very-secure-password-2026";
    private static final String PLATFORM_URL = "/api/v1/platform/tenants/";
    private static final String TENANT_URL = "/api/v1/tenants/";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PlatformRoleAssignmentRepository platformRoleAssignmentRepository;

    @Autowired
    private TenantRepository tenantRepository;

    @Autowired
    private MembershipRepository membershipRepository;

    @Autowired
    private SubscriptionPlanRepository planRepository;

    @Autowired
    private TenantSubscriptionRepository subscriptionRepository;

    @Test
    void superAdminCanCreateAndViewTenantSubscriptionHistory() throws Exception {
        User superAdmin = saveUser();
        grantSuperAdmin(superAdmin);
        Tenant tenant = saveTenant(TenantStatus.ACTIVE);
        SubscriptionPlan plan = savePlan(SubscriptionPlanStatus.ACTIVE);
        Cookie session = login(superAdmin);

        MvcResult result = mockMvc.perform(withCsrf(post(platformSubscriptionsUrl(tenant))
                        .cookie(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createRequest(plan, NOW, null))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tenantId").value(tenant.id().toString()))
                .andExpect(jsonPath("$.planId").value(plan.id().toString()))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.endAt").value(nullValue()))
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andReturn();
        UUID subscriptionId = UUID.fromString(
                objectMapper.readTree(result.getResponse().getContentAsByteArray()).get("id").asText());

        mockMvc.perform(get(platformSubscriptionsUrl(tenant)).cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentSubscription.id").value(subscriptionId.toString()))
                .andExpect(jsonPath("$.history[0].planId").value(plan.id().toString()));
    }

    @Test
    void tenantAdminCanViewOwnHistoryButCannotManageSubscriptions() throws Exception {
        User administrator = saveUser();
        Tenant tenant = saveTenant(TenantStatus.ACTIVE);
        saveMembership(administrator, tenant, MembershipRole.TENANT_ADMIN);
        SubscriptionPlan plan = savePlan(SubscriptionPlanStatus.ACTIVE);
        TenantSubscription subscription = saveSubscription(tenant, plan, TenantSubscriptionStatus.ACTIVE);
        Cookie session = login(administrator);

        mockMvc.perform(get(tenantSubscriptionUrl(tenant)).cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentSubscription.id").value(subscription.id().toString()))
                .andExpect(jsonPath("$.history[0].status").value("ACTIVE"));

        mockMvc.perform(withCsrf(post(platformSubscriptionsUrl(tenant))
                        .cookie(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createRequest(plan, NOW, null))))
                .andExpect(status().isForbidden());
        mockMvc.perform(withCsrf(patch(platformSubscriptionsUrl(tenant) + "/" + subscription.id() + "/cancel")
                        .cookie(session)))
                .andExpect(status().isForbidden());
        mockMvc.perform(withCsrf(patch(platformSubscriptionsUrl(tenant) + "/" + subscription.id() + "/change-plan")
                        .cookie(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(
                                new ChangeTenantSubscriptionPlanRequest(plan.id())))))
                .andExpect(status().isForbidden());
    }

    @Test
    void tenantCannotViewAnotherTenantsSubscriptionHistory() throws Exception {
        User administrator = saveUser();
        Tenant ownTenant = saveTenant(TenantStatus.ACTIVE);
        Tenant otherTenant = saveTenant(TenantStatus.ACTIVE);
        saveMembership(administrator, ownTenant, MembershipRole.TENANT_ADMIN);
        SubscriptionPlan plan = savePlan(SubscriptionPlanStatus.ACTIVE);
        saveSubscription(otherTenant, plan, TenantSubscriptionStatus.ACTIVE);
        Cookie session = login(administrator);

        mockMvc.perform(get(tenantSubscriptionUrl(otherTenant)).cookie(session))
                .andExpect(status().isNotFound());
    }

    @Test
    void supportAndTenantUsersCannotViewSubscriptionHistory() throws Exception {
        Tenant tenant = saveTenant(TenantStatus.ACTIVE);
        for (MembershipRole role : Set.of(MembershipRole.AGENT_SUPPORT, MembershipRole.USER)) {
            User member = saveUser();
            saveMembership(member, tenant, role);
            Cookie session = login(member);

            mockMvc.perform(get(tenantSubscriptionUrl(tenant)).cookie(session))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void inactivePlansAndInvalidEndDatesAreRejected() throws Exception {
        User superAdmin = saveUser();
        grantSuperAdmin(superAdmin);
        Tenant tenant = saveTenant(TenantStatus.ACTIVE);
        SubscriptionPlan activePlan = savePlan(SubscriptionPlanStatus.ACTIVE);
        SubscriptionPlan inactivePlan = savePlan(SubscriptionPlanStatus.INACTIVE);
        Cookie session = login(superAdmin);

        mockMvc.perform(withCsrf(post(platformSubscriptionsUrl(tenant))
                        .cookie(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createRequest(activePlan, NOW, NOW))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(withCsrf(post(platformSubscriptionsUrl(tenant))
                        .cookie(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createRequest(activePlan, Instant.now().plusSeconds(3600), null))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(withCsrf(post(platformSubscriptionsUrl(tenant))
                        .cookie(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createRequest(
                                activePlan, NOW.minusSeconds(3600), NOW.minusSeconds(1800)))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(withCsrf(post(platformSubscriptionsUrl(tenant))
                        .cookie(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createRequest(inactivePlan, NOW, null))))
                .andExpect(status().isConflict());
        assertFalse(subscriptionRepository.existsByTenantIdAndStatus(
                tenant.id(), TenantSubscriptionStatus.ACTIVE));
    }

    @Test
    void duplicateActiveSubscriptionIsRejectedWithoutReplacingTheExistingOne() throws Exception {
        User superAdmin = saveUser();
        grantSuperAdmin(superAdmin);
        Tenant tenant = saveTenant(TenantStatus.ACTIVE);
        SubscriptionPlan firstPlan = savePlan(SubscriptionPlanStatus.ACTIVE);
        SubscriptionPlan secondPlan = savePlan(SubscriptionPlanStatus.ACTIVE);
        Cookie session = login(superAdmin);

        mockMvc.perform(withCsrf(post(platformSubscriptionsUrl(tenant))
                        .cookie(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createRequest(firstPlan, NOW, null))))
                .andExpect(status().isCreated());
        mockMvc.perform(withCsrf(post(platformSubscriptionsUrl(tenant))
                        .cookie(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createRequest(secondPlan, NOW, null))))
                .andExpect(status().isConflict());

        assertEquals(1, subscriptionRepository.findAllByTenantIdOrderByCreatedAtAscIdAsc(tenant.id()).size());
    }

    @Test
    void databaseConstraintRejectsMoreThanOneActiveSubscriptionForATenant() {
        Tenant tenant = saveTenant(TenantStatus.ACTIVE);
        SubscriptionPlan plan = savePlan(SubscriptionPlanStatus.ACTIVE);
        saveSubscription(tenant, plan, TenantSubscriptionStatus.ACTIVE);
        TenantSubscription duplicate = new TenantSubscription(
                UUID.randomUUID(),
                tenant.id(),
                plan.id(),
                TenantSubscriptionStatus.ACTIVE,
                NOW,
                null,
                NOW,
                NOW);

        assertThrows(
                DataIntegrityViolationException.class,
                () -> subscriptionRepository.saveAndFlush(TenantSubscriptionJpaEntity.fromDomain(duplicate)));
    }

    @Test
    void changingPlanClosesTheOldRecordAndPreservesHistory() throws Exception {
        User superAdmin = saveUser();
        grantSuperAdmin(superAdmin);
        Tenant tenant = saveTenant(TenantStatus.ACTIVE);
        SubscriptionPlan oldPlan = savePlan(SubscriptionPlanStatus.ACTIVE);
        SubscriptionPlan newPlan = savePlan(SubscriptionPlanStatus.ACTIVE);
        TenantSubscription oldSubscription = saveSubscription(tenant, oldPlan, TenantSubscriptionStatus.ACTIVE);
        Cookie session = login(superAdmin);

        mockMvc.perform(withCsrf(patch(platformSubscriptionsUrl(tenant) + "/" + oldSubscription.id() + "/change-plan")
                        .cookie(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(
                                new ChangeTenantSubscriptionPlanRequest(newPlan.id())))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.planId").value(newPlan.id().toString()))
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        mockMvc.perform(get(platformSubscriptionsUrl(tenant)).cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.history.length()").value(2))
                .andExpect(jsonPath("$.history[0].status").value("CANCELLED"))
                .andExpect(jsonPath("$.history[0].endAt").isNotEmpty())
                .andExpect(jsonPath("$.history[0].planId").value(oldPlan.id().toString()))
                .andExpect(jsonPath("$.history[1].status").value("ACTIVE"));
    }

    @Test
    void cancellingAnActiveSubscriptionSetsItsEndAndClearsCurrent() throws Exception {
        User superAdmin = saveUser();
        grantSuperAdmin(superAdmin);
        Tenant tenant = saveTenant(TenantStatus.ACTIVE);
        SubscriptionPlan plan = savePlan(SubscriptionPlanStatus.ACTIVE);
        TenantSubscription subscription = saveSubscription(tenant, plan, TenantSubscriptionStatus.ACTIVE);
        Cookie session = login(superAdmin);

        mockMvc.perform(withCsrf(patch(platformSubscriptionsUrl(tenant) + "/" + subscription.id() + "/cancel")
                        .cookie(session)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.endAt").isNotEmpty());
        mockMvc.perform(get(platformSubscriptionsUrl(tenant)).cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentSubscription").value(nullValue()))
                .andExpect(jsonPath("$.history.length()").value(1));
    }

    @Test
    void suspendedTenantAllowsSubscriptionReadsButRejectsTenantSideWrites() throws Exception {
        User administrator = saveUser();
        Tenant tenant = saveTenant(TenantStatus.SUSPENDED);
        saveMembership(administrator, tenant, MembershipRole.TENANT_ADMIN);
        SubscriptionPlan plan = savePlan(SubscriptionPlanStatus.ACTIVE);
        saveSubscription(tenant, plan, TenantSubscriptionStatus.ACTIVE);
        Cookie session = login(administrator);

        mockMvc.perform(get(tenantSubscriptionUrl(tenant)).cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentSubscription.status").value("ACTIVE"));
        mockMvc.perform(withCsrf(patch(tenantSubscriptionUrl(tenant))
                        .cookie(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}")))
                .andExpect(status().isForbidden());
    }

    @Test
    void platformAndTenantSubscriptionEndpointsRequireAuthentication() throws Exception {
        Tenant tenant = saveTenant(TenantStatus.ACTIVE);
        UUID subscriptionId = UUID.randomUUID();

        mockMvc.perform(get(platformSubscriptionsUrl(tenant))).andExpect(status().isUnauthorized());
        mockMvc.perform(post(platformSubscriptionsUrl(tenant))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(patch(platformSubscriptionsUrl(tenant) + "/" + subscriptionId + "/cancel"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get(tenantSubscriptionUrl(tenant))).andExpect(status().isUnauthorized());
    }

    private User saveUser() {
        User user = new User(
                UUID.randomUUID(),
                UUID.randomUUID() + "@example.test",
                "Subscription Test User",
                new PasswordHash(passwordEncoder.encode(PASSWORD)),
                UserStatus.ACTIVE,
                0,
                NOW,
                NOW);
        userRepository.saveAndFlush(UserJpaEntity.fromDomain(user));
        return user;
    }

    private void grantSuperAdmin(User user) {
        platformRoleAssignmentRepository.saveAndFlush(PlatformRoleAssignmentJpaEntity.fromDomain(
                new PlatformRoleAssignment(user.id(), PlatformRole.SUPER_ADMIN, NOW)));
    }

    private Tenant saveTenant(TenantStatus status) {
        Tenant tenant = new Tenant(UUID.randomUUID(), "Subscription tenant", status, NOW, NOW);
        return tenantRepository.saveAndFlush(TenantJpaEntity.fromDomain(tenant)).toDomain();
    }

    private void saveMembership(User user, Tenant tenant, MembershipRole role) {
        Membership membership = new Membership(
                UUID.randomUUID(),
                user.id(),
                tenant.id(),
                role,
                MembershipStatus.ACTIVE,
                NOW,
                NOW);
        membershipRepository.saveAndFlush(MembershipJpaEntity.fromDomain(membership));
    }

    private SubscriptionPlan savePlan(SubscriptionPlanStatus status) {
        SubscriptionPlan plan = new SubscriptionPlan(
                UUID.randomUUID(),
                "Subscription plan " + UUID.randomUUID(),
                "A plan for subscription integration testing",
                new BigDecimal("29.99"),
                "EUR",
                BillingInterval.MONTHLY,
                100,
                20,
                Set.of(),
                status,
                NOW,
                NOW);
        return planRepository
                .saveAndFlush(SubscriptionPlanJpaEntity.fromDomain(plan, Set.of()))
                .toDomain();
    }

    private TenantSubscription saveSubscription(
            Tenant tenant, SubscriptionPlan plan, TenantSubscriptionStatus status) {
        TenantSubscription subscription = new TenantSubscription(
                UUID.randomUUID(), tenant.id(), plan.id(), status, NOW, null, NOW, NOW);
        return subscriptionRepository
                .saveAndFlush(TenantSubscriptionJpaEntity.fromDomain(subscription))
                .toDomain();
    }

    private Cookie login(User user) throws Exception {
        MvcResult result = mockMvc.perform(withCsrf(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(new LoginRequest(user.email(), PASSWORD)))))
                .andExpect(status().isOk())
                .andReturn();
        Cookie session = result.getResponse().getCookie("SESSION");
        assertNotNull(session, "Login did not return a session cookie");
        return session;
    }

    private MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder request) throws Exception {
        MvcResult csrfResult = mockMvc.perform(get("/api/v1/auth/csrf"))
                .andExpect(status().isNoContent())
                .andReturn();
        Cookie tokenCookie = csrfResult.getResponse().getCookie("XSRF-TOKEN");
        assertNotNull(tokenCookie, "CSRF endpoint did not return a token cookie");
        return request.cookie(tokenCookie).header("X-XSRF-TOKEN", tokenCookie.getValue());
    }

    private String createRequest(SubscriptionPlan plan, Instant startAt, Instant endAt) throws Exception {
        return objectMapper.writeValueAsString(new CreateTenantSubscriptionRequest(plan.id(), startAt, endAt));
    }

    private static String platformSubscriptionsUrl(Tenant tenant) {
        return PLATFORM_URL + tenant.id() + "/subscriptions";
    }

    private static String tenantSubscriptionUrl(Tenant tenant) {
        return TENANT_URL + tenant.id() + "/subscription";
    }
}
