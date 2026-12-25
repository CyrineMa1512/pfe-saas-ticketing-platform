package com.pfesaas.platform.membership.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pfesaas.platform.identity.PasswordHash;
import com.pfesaas.platform.identity.User;
import com.pfesaas.platform.identity.UserStatus;
import com.pfesaas.platform.identity.auth.api.LoginRequest;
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
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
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
class MembershipManagementIntegrationTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");
    private static final String PASSWORD = "very-secure-password-2026";
    private static final String MEMBERS_URL = "/api/v1/tenants/";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TenantRepository tenantRepository;

    @Autowired
    private MembershipRepository membershipRepository;

    @Autowired
    private SubscriptionPlanRepository subscriptionPlanRepository;

    @Autowired
    private TenantSubscriptionRepository tenantSubscriptionRepository;

    @Test
    void tenantAdminListsOnlySafeMemberFieldsWithPagination() throws Exception {
        User administrator = saveUser();
        User member = saveUser();
        Tenant tenant = saveTenant(TenantStatus.ACTIVE);
        saveMembership(administrator, tenant, MembershipRole.TENANT_ADMIN, MembershipStatus.ACTIVE);
        saveMembership(member, tenant, MembershipRole.AGENT_SUPPORT, MembershipStatus.SUSPENDED);
        Cookie session = login(administrator);

        MvcResult result = mockMvc.perform(get(membersUrl(tenant))
                        .queryParam("page", "0")
                        .queryParam("size", "1")
                        .cookie(session))
                .andExpect(status().isOk())
                .andReturn();

        TenantMemberPageResponse page =
                objectMapper.readValue(result.getResponse().getContentAsByteArray(), TenantMemberPageResponse.class);
        assertEquals(0, page.page());
        assertEquals(1, page.size());
        assertEquals(2, page.totalElements());
        assertEquals(2, page.totalPages());
        assertFalse(page.content().isEmpty());
        assertFalse(page.last());
        String response = result.getResponse().getContentAsString();
        assertFalse(response.contains("passwordHash"));
        assertFalse(response.contains("authVersion"));
        assertFalse(response.contains("sessionId"));
        assertTrue(response.contains("email"));
        assertTrue(response.contains("displayName"));
    }

    @Test
    void tenantAdminAddsExistingUserAndDuplicateMembershipIsRejected() throws Exception {
        User administrator = saveUser();
        User target = saveUser();
        Tenant tenant = saveTenant(TenantStatus.ACTIVE);
        saveMembership(administrator, tenant, MembershipRole.TENANT_ADMIN, MembershipStatus.ACTIVE);
        Cookie session = login(administrator);

        mockMvc.perform(withCsrf(post(membersUrl(tenant))
                        .cookie(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(
                                new AddTenantMemberRequest(target.id(), MembershipRole.AGENT_SUPPORT)))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.userId").value(target.id().toString()))
                .andExpect(jsonPath("$.email").value(target.email()))
                .andExpect(jsonPath("$.displayName").value(target.displayName()))
                .andExpect(jsonPath("$.role").value("AGENT_SUPPORT"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.sessionId").doesNotExist());

        mockMvc.perform(withCsrf(post(membersUrl(tenant))
                        .cookie(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(
                                new AddTenantMemberRequest(target.id(), MembershipRole.USER)))))
                .andExpect(status().isConflict());
    }

    @Test
    void sameGlobalUserCanHaveMembershipsInDifferentTenants() throws Exception {
        User administrator = saveUser();
        User target = saveUser();
        Tenant firstTenant = saveTenant(TenantStatus.ACTIVE);
        Tenant secondTenant = saveTenant(TenantStatus.ACTIVE);
        saveMembership(administrator, firstTenant, MembershipRole.TENANT_ADMIN, MembershipStatus.ACTIVE);
        saveMembership(administrator, secondTenant, MembershipRole.TENANT_ADMIN, MembershipStatus.ACTIVE);
        Cookie session = login(administrator);

        for (Tenant tenant : List.of(firstTenant, secondTenant)) {
            mockMvc.perform(withCsrf(post(membersUrl(tenant))
                            .cookie(session)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsBytes(
                                    new AddTenantMemberRequest(target.id(), MembershipRole.USER)))))
                    .andExpect(status().isCreated());
        }

        assertTrue(membershipRepository.findByUserIdAndTenantId(target.id(), firstTenant.id()).isPresent());
        assertTrue(membershipRepository.findByUserIdAndTenantId(target.id(), secondTenant.id()).isPresent());
    }

    @Test
    void tenantAdminChangesRoleAndCanSuspendAndReactivateMember() throws Exception {
        User administrator = saveUser();
        User member = saveUser();
        Tenant tenant = saveTenant(TenantStatus.ACTIVE);
        saveMembership(administrator, tenant, MembershipRole.TENANT_ADMIN, MembershipStatus.ACTIVE);
        Membership targetMembership =
                saveMembership(member, tenant, MembershipRole.USER, MembershipStatus.ACTIVE);
        Cookie adminSession = login(administrator);
        Cookie memberSession = login(member);

        mockMvc.perform(get(membersUrl(tenant)).cookie(memberSession))
                .andExpect(status().isForbidden());

        mockMvc.perform(withCsrf(patch(memberUrl(tenant, targetMembership) + "/role")
                        .cookie(adminSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(
                                new ChangeTenantMemberRoleRequest(MembershipRole.AGENT_SUPPORT)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("AGENT_SUPPORT"))
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        mockMvc.perform(withCsrf(patch(memberUrl(tenant, targetMembership) + "/suspend").cookie(adminSession)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUSPENDED"));
        mockMvc.perform(get(membersUrl(tenant)).cookie(memberSession))
                .andExpect(status().isNotFound());

        mockMvc.perform(withCsrf(patch(memberUrl(tenant, targetMembership) + "/reactivate").cookie(adminSession)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));
        mockMvc.perform(get(membersUrl(tenant)).cookie(memberSession))
                .andExpect(status().isForbidden());
    }

    @Test
    void lastActiveTenantAdminCannotBeSuspendedOrDemoted() throws Exception {
        User administrator = saveUser();
        Tenant tenant = saveTenant(TenantStatus.ACTIVE);
        Membership membership =
                saveMembership(administrator, tenant, MembershipRole.TENANT_ADMIN, MembershipStatus.ACTIVE);
        Cookie session = login(administrator);

        mockMvc.perform(withCsrf(patch(memberUrl(tenant, membership) + "/suspend").cookie(session)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("The tenant must retain at least one active Tenant Admin"));
        mockMvc.perform(withCsrf(patch(memberUrl(tenant, membership) + "/role")
                        .cookie(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(
                                new ChangeTenantMemberRoleRequest(MembershipRole.USER)))))
                .andExpect(status().isConflict());

        Membership unchanged = membershipRepository.findById(membership.id()).orElseThrow().toDomain();
        assertEquals(MembershipRole.TENANT_ADMIN, unchanged.role());
        assertEquals(MembershipStatus.ACTIVE, unchanged.status());
    }

    @Test
    void crossTenantSelectorsAndMembershipIdsReturnNotFound() throws Exception {
        User firstTenantAdmin = saveUser();
        User secondTenantAdmin = saveUser();
        User member = saveUser();
        Tenant firstTenant = saveTenant(TenantStatus.ACTIVE);
        Tenant secondTenant = saveTenant(TenantStatus.ACTIVE);
        saveMembership(firstTenantAdmin, firstTenant, MembershipRole.TENANT_ADMIN, MembershipStatus.ACTIVE);
        saveMembership(secondTenantAdmin, secondTenant, MembershipRole.TENANT_ADMIN, MembershipStatus.ACTIVE);
        Membership foreignMembership =
                saveMembership(member, secondTenant, MembershipRole.USER, MembershipStatus.ACTIVE);
        Cookie session = login(firstTenantAdmin);

        mockMvc.perform(get(membersUrl(secondTenant)).cookie(session))
                .andExpect(status().isNotFound());
        mockMvc.perform(withCsrf(patch(memberUrl(firstTenant, foreignMembership) + "/role")
                        .cookie(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(
                                new ChangeTenantMemberRoleRequest(MembershipRole.AGENT_SUPPORT)))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Resource not found"));
    }

    @Test
    void agentSupportAndTenantUserCannotManageMemberships() throws Exception {
        Tenant tenant = saveTenant(TenantStatus.ACTIVE);
        for (MembershipRole role : List.of(MembershipRole.AGENT_SUPPORT, MembershipRole.USER)) {
            User actor = saveUser();
            saveMembership(actor, tenant, role, MembershipStatus.ACTIVE);
            Cookie session = login(actor);

            mockMvc.perform(get(membersUrl(tenant)).cookie(session))
                    .andExpect(status().isForbidden());
            mockMvc.perform(withCsrf(post(membersUrl(tenant))
                            .cookie(session)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsBytes(
                                    new AddTenantMemberRequest(UUID.randomUUID(), MembershipRole.USER)))))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void unauthenticatedMembershipRequestsReturnUnauthorized() throws Exception {
        Tenant tenant = saveTenant(TenantStatus.ACTIVE);
        UUID membershipId = UUID.randomUUID();

        mockMvc.perform(get(membersUrl(tenant))).andExpect(status().isUnauthorized());
        mockMvc.perform(post(membersUrl(tenant))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(
                                new AddTenantMemberRequest(UUID.randomUUID(), MembershipRole.USER))))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(patch(membersUrl(tenant) + "/" + membershipId + "/suspend"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void suspendedTenantRejectsMembershipWritesButAllowsMemberReads() throws Exception {
        User administrator = saveUser();
        User member = saveUser();
        Tenant tenant = saveTenant(TenantStatus.SUSPENDED);
        saveMembership(administrator, tenant, MembershipRole.TENANT_ADMIN, MembershipStatus.ACTIVE);
        Membership target =
                saveMembership(member, tenant, MembershipRole.USER, MembershipStatus.ACTIVE);
        Cookie session = login(administrator);

        mockMvc.perform(get(membersUrl(tenant)).cookie(session))
                .andExpect(status().isOk());
        mockMvc.perform(withCsrf(post(membersUrl(tenant))
                        .cookie(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(
                                new AddTenantMemberRequest(UUID.randomUUID(), MembershipRole.USER)))))
                .andExpect(status().isForbidden());
        mockMvc.perform(withCsrf(patch(memberUrl(tenant, target) + "/suspend").cookie(session)))
                .andExpect(status().isForbidden());
    }

    @Test
    void leftMembershipCannotBeDuplicatedReactivatedOrChanged() throws Exception {
        User administrator = saveUser();
        User formerMember = saveUser();
        Tenant tenant = saveTenant(TenantStatus.ACTIVE);
        saveMembership(administrator, tenant, MembershipRole.TENANT_ADMIN, MembershipStatus.ACTIVE);
        Membership leftMembership =
                saveMembership(formerMember, tenant, MembershipRole.USER, MembershipStatus.LEFT);
        Cookie session = login(administrator);

        mockMvc.perform(withCsrf(post(membersUrl(tenant))
                        .cookie(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(
                                new AddTenantMemberRequest(formerMember.id(), MembershipRole.USER)))))
                .andExpect(status().isConflict());
        mockMvc.perform(withCsrf(patch(memberUrl(tenant, leftMembership) + "/reactivate").cookie(session)))
                .andExpect(status().isConflict());
        mockMvc.perform(withCsrf(patch(memberUrl(tenant, leftMembership) + "/role")
                        .cookie(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(
                                new ChangeTenantMemberRoleRequest(MembershipRole.AGENT_SUPPORT)))))
                .andExpect(status().isConflict());
    }

    @Test
    void invalidRolesAndUnknownGlobalUsersAreRejected() throws Exception {
        User administrator = saveUser();
        Tenant tenant = saveTenant(TenantStatus.ACTIVE);
        saveMembership(administrator, tenant, MembershipRole.TENANT_ADMIN, MembershipStatus.ACTIVE);
        Cookie session = login(administrator);

        mockMvc.perform(withCsrf(post(membersUrl(tenant))
                        .cookie(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"userId":"%s","role":"SUPER_ADMIN"}
                                """.formatted(UUID.randomUUID()))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(withCsrf(post(membersUrl(tenant))
                        .cookie(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(
                                new AddTenantMemberRequest(UUID.randomUUID(), MembershipRole.USER)))))
                .andExpect(status().isNotFound());
    }

    @Test
    void activeMemberQuotaAllowsCapacityAndRejectsAdditionAtLimit() throws Exception {
        User administrator = saveUser();
        User firstMember = saveUser();
        User overQuotaMember = saveUser();
        Tenant tenant = saveTenant(TenantStatus.ACTIVE, 2, SubscriptionPlanStatus.ACTIVE, null);
        saveMembership(administrator, tenant, MembershipRole.TENANT_ADMIN, MembershipStatus.ACTIVE);
        Cookie session = login(administrator);

        mockMvc.perform(withCsrf(post(membersUrl(tenant))
                        .cookie(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(
                                new AddTenantMemberRequest(firstMember.id(), MembershipRole.USER)))))
                .andExpect(status().isCreated());

        mockMvc.perform(withCsrf(post(membersUrl(tenant))
                        .cookie(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(
                                new AddTenantMemberRequest(overQuotaMember.id(), MembershipRole.USER)))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("The active member quota for this tenant has been reached"));
        assertFalse(membershipRepository.existsByUserIdAndTenantId(overQuotaMember.id(), tenant.id()));
    }

    @Test
    void suspendedAndLeftMembershipsDoNotConsumeActiveMemberCapacity() throws Exception {
        User administrator = saveUser();
        User suspendedUser = saveUser();
        User leftUser = saveUser();
        User newUser = saveUser();
        Tenant tenant = saveTenant(TenantStatus.ACTIVE, 2, SubscriptionPlanStatus.ACTIVE, null);
        saveMembership(administrator, tenant, MembershipRole.TENANT_ADMIN, MembershipStatus.ACTIVE);
        saveMembership(suspendedUser, tenant, MembershipRole.USER, MembershipStatus.SUSPENDED);
        saveMembership(leftUser, tenant, MembershipRole.USER, MembershipStatus.LEFT);
        Cookie session = login(administrator);

        mockMvc.perform(withCsrf(post(membersUrl(tenant))
                        .cookie(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(
                                new AddTenantMemberRequest(newUser.id(), MembershipRole.USER)))))
                .andExpect(status().isCreated());
    }

    @Test
    void reactivationChecksQuotaAndRoleChangesDoNotConsumeCapacity() throws Exception {
        User administrator = saveUser();
        User targetUser = saveUser();
        User suspendedUser = saveUser();
        Tenant tenant = saveTenant(TenantStatus.ACTIVE, 2, SubscriptionPlanStatus.ACTIVE, null);
        saveMembership(administrator, tenant, MembershipRole.TENANT_ADMIN, MembershipStatus.ACTIVE);
        Membership target = saveMembership(targetUser, tenant, MembershipRole.USER, MembershipStatus.ACTIVE);
        Membership suspended =
                saveMembership(suspendedUser, tenant, MembershipRole.USER, MembershipStatus.SUSPENDED);
        Cookie session = login(administrator);

        mockMvc.perform(withCsrf(patch(memberUrl(tenant, target) + "/role")
                        .cookie(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(
                                new ChangeTenantMemberRoleRequest(MembershipRole.AGENT_SUPPORT)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("AGENT_SUPPORT"));

        mockMvc.perform(withCsrf(patch(memberUrl(tenant, suspended) + "/reactivate").cookie(session)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("The active member quota for this tenant has been reached"));
        assertEquals(
                MembershipStatus.SUSPENDED,
                membershipRepository.findById(suspended.id()).orElseThrow().toDomain().status());
    }

    @Test
    void suspendingMemberFreesCapacityAndReactivationWorksWhenThereIsRoom() throws Exception {
        User administrator = saveUser();
        User targetUser = saveUser();
        User replacementUser = saveUser();
        Tenant tenant = saveTenant(TenantStatus.ACTIVE, 2, SubscriptionPlanStatus.ACTIVE, null);
        saveMembership(administrator, tenant, MembershipRole.TENANT_ADMIN, MembershipStatus.ACTIVE);
        Membership target = saveMembership(targetUser, tenant, MembershipRole.USER, MembershipStatus.ACTIVE);
        Cookie session = login(administrator);

        mockMvc.perform(withCsrf(patch(memberUrl(tenant, target) + "/suspend").cookie(session)))
                .andExpect(status().isOk());
        mockMvc.perform(withCsrf(patch(memberUrl(tenant, target) + "/reactivate").cookie(session)))
                .andExpect(status().isOk());
        mockMvc.perform(withCsrf(patch(memberUrl(tenant, target) + "/suspend").cookie(session)))
                .andExpect(status().isOk());
        mockMvc.perform(withCsrf(post(membersUrl(tenant))
                        .cookie(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(
                                new AddTenantMemberRequest(replacementUser.id(), MembershipRole.USER)))))
                .andExpect(status().isCreated());
        mockMvc.perform(withCsrf(patch(memberUrl(tenant, target) + "/reactivate").cookie(session)))
                .andExpect(status().isConflict());
    }

    @Test
    void missingExpiredAndInactiveSubscriptionRejectMemberAddition() throws Exception {
        User administrator = saveUser();
        User target = saveUser();

        Tenant missingSubscriptionTenant = saveTenant(TenantStatus.ACTIVE);
        saveMembership(administrator, missingSubscriptionTenant, MembershipRole.TENANT_ADMIN, MembershipStatus.ACTIVE);
        tenantSubscriptionRepository.deleteAll(
                tenantSubscriptionRepository.findAllByTenantIdOrderByCreatedAtAscIdAsc(missingSubscriptionTenant.id()));
        Cookie session = login(administrator);
        mockMvc.perform(withCsrf(post(membersUrl(missingSubscriptionTenant))
                        .cookie(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(
                                new AddTenantMemberRequest(target.id(), MembershipRole.USER)))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("An active subscription is required for this operation"));

        Tenant expiredTenant =
                saveTenant(TenantStatus.ACTIVE, 5, SubscriptionPlanStatus.ACTIVE, Instant.now().minusSeconds(2));
        User expiredAdmin = saveUser();
        saveMembership(expiredAdmin, expiredTenant, MembershipRole.TENANT_ADMIN, MembershipStatus.ACTIVE);
        Cookie expiredSession = login(expiredAdmin);
        mockMvc.perform(withCsrf(post(membersUrl(expiredTenant))
                        .cookie(expiredSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(
                                new AddTenantMemberRequest(target.id(), MembershipRole.USER)))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("The tenant subscription has expired"));

        Tenant inactivePlanTenant =
                saveTenant(TenantStatus.ACTIVE, 5, SubscriptionPlanStatus.INACTIVE, null);
        User inactivePlanAdmin = saveUser();
        saveMembership(inactivePlanAdmin, inactivePlanTenant, MembershipRole.TENANT_ADMIN, MembershipStatus.ACTIVE);
        Cookie inactivePlanSession = login(inactivePlanAdmin);
        mockMvc.perform(withCsrf(post(membersUrl(inactivePlanTenant))
                        .cookie(inactivePlanSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(
                                new AddTenantMemberRequest(target.id(), MembershipRole.USER)))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("The tenant subscription plan is inactive"));
    }

    private User saveUser() {
        User user = new User(
                UUID.randomUUID(),
                UUID.randomUUID() + "@example.test",
                "Membership User",
                new PasswordHash(passwordEncoder.encode(PASSWORD)),
                UserStatus.ACTIVE,
                0,
                NOW,
                NOW);
        userRepository.saveAndFlush(UserJpaEntity.fromDomain(user));
        return user;
    }

    private Tenant saveTenant(TenantStatus status) {
        return saveTenant(status, 100, SubscriptionPlanStatus.ACTIVE, null);
    }

    private Tenant saveTenant(
            TenantStatus status, int maxActiveMembers, SubscriptionPlanStatus planStatus, Instant endAt) {
        Tenant tenant = new Tenant(UUID.randomUUID(), "Membership tenant " + UUID.randomUUID(), status, NOW, NOW);
        tenantRepository.saveAndFlush(TenantJpaEntity.fromDomain(tenant));
        Instant now = Instant.now();
        SubscriptionPlan plan = new SubscriptionPlan(
                UUID.randomUUID(),
                "Test plan " + UUID.randomUUID(),
                "Plan used by membership quota integration tests",
                java.math.BigDecimal.ZERO,
                "USD",
                BillingInterval.MONTHLY,
                100,
                maxActiveMembers,
                Set.of(),
                planStatus,
                NOW,
                NOW);
        subscriptionPlanRepository.saveAndFlush(SubscriptionPlanJpaEntity.fromDomain(plan, Set.of()));
        Instant startAt = endAt != null && !endAt.isAfter(now)
                ? endAt.minusSeconds(60)
                : now.minusSeconds(60);
        TenantSubscription subscription = new TenantSubscription(
                UUID.randomUUID(),
                tenant.id(),
                plan.id(),
                TenantSubscriptionStatus.ACTIVE,
                startAt,
                endAt,
                NOW,
                NOW);
        tenantSubscriptionRepository.saveAndFlush(TenantSubscriptionJpaEntity.fromDomain(subscription));
        return tenant;
    }

    private Membership saveMembership(User user, Tenant tenant, MembershipRole role, MembershipStatus status) {
        Membership membership = new Membership(
                UUID.randomUUID(), user.id(), tenant.id(), role, status, NOW, NOW);
        membershipRepository.saveAndFlush(MembershipJpaEntity.fromDomain(membership));
        return membership;
    }

    private Cookie login(User user) throws Exception {
        MvcResult result = mockMvc.perform(withCsrf(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(new LoginRequest(user.email(), PASSWORD)))))
                .andExpect(status().isOk())
                .andReturn();
        Cookie session = result.getResponse().getCookie("SESSION");
        if (session == null) {
            throw new AssertionError("Login did not return a session cookie");
        }
        return session;
    }

    private MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder request) throws Exception {
        MvcResult csrfResult = mockMvc.perform(get("/api/v1/auth/csrf"))
                .andExpect(status().isNoContent())
                .andReturn();
        Cookie tokenCookie = csrfResult.getResponse().getCookie("XSRF-TOKEN");
        return request.cookie(tokenCookie).header("X-XSRF-TOKEN", tokenCookie.getValue());
    }

    private String membersUrl(Tenant tenant) {
        return MEMBERS_URL + tenant.id() + "/members";
    }

    private String memberUrl(Tenant tenant, Membership membership) {
        return membersUrl(tenant) + "/" + membership.id();
    }
}
