package com.pfesaas.platform.audit.api;

import com.pfesaas.platform.audit.AuditAction;
import com.pfesaas.platform.audit.AuditEventService;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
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
import com.pfesaas.platform.subscription.TenantSubscriptionManagementService;
import com.pfesaas.platform.subscription.TenantSubscriptionStatus;
import com.pfesaas.platform.subscription.persistence.SubscriptionPlanJpaEntity;
import com.pfesaas.platform.subscription.persistence.SubscriptionPlanRepository;
import com.pfesaas.platform.subscription.persistence.TenantSubscriptionJpaEntity;
import com.pfesaas.platform.subscription.persistence.TenantSubscriptionRepository;
import com.pfesaas.platform.tenant.Tenant;
import com.pfesaas.platform.tenant.TenantService;
import com.pfesaas.platform.tenant.TenantStatus;
import com.pfesaas.platform.tenant.persistence.TenantJpaEntity;
import com.pfesaas.platform.tenant.persistence.TenantRepository;
import com.pfesaas.platform.ticket.TicketPriority;
import com.pfesaas.platform.ticket.TicketStatus;
import jakarta.servlet.http.Cookie;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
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
class AuditDashboardIntegrationTest {

    private static final String PASSWORD = "very-secure-password-2026";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private UserRepository userRepository;
    @Autowired private TenantRepository tenantRepository;
    @Autowired private MembershipRepository membershipRepository;
    @Autowired private SubscriptionPlanRepository planRepository;
    @Autowired private TenantSubscriptionRepository subscriptionRepository;
    @Autowired private PlatformRoleAssignmentRepository platformRoleAssignmentRepository;
    @Autowired private TenantService tenantService;
    @Autowired private TenantSubscriptionManagementService subscriptionManagementService;
    @Autowired private AuditEventService auditEventService;

    @Test
    void businessMutationsWriteSafeAuditEventsAndKeepTenantAdminHistoryPaged() throws Exception {
        Fixture fixture = fixture();
        Cookie adminSession = login(fixture.admin());
        Cookie userSession = login(fixture.user());
        Cookie agentSession = login(fixture.agent());
        User addedUser = saveUser("added");

        MvcResult addedMemberResult = mockMvc.perform(withCsrf(post(membersUrl(fixture.tenant()))
                        .cookie(adminSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(new com.pfesaas.platform.membership.api
                                .AddTenantMemberRequest(addedUser.id(), MembershipRole.USER)))))
                .andExpect(status().isCreated())
                .andReturn();
        UUID addedMembershipId = UUID.fromString(
                objectMapper.readTree(addedMemberResult.getResponse().getContentAsByteArray())
                        .get("membershipId")
                        .asText());
        mockMvc.perform(withCsrf(patch(membersUrl(fixture.tenant()) + "/" + addedMembershipId + "/role")
                        .cookie(adminSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"AGENT_SUPPORT\"}")))
                .andExpect(status().isOk());
        mockMvc.perform(withCsrf(patch(membersUrl(fixture.tenant()) + "/" + addedMembershipId + "/suspend")
                        .cookie(adminSession)))
                .andExpect(status().isOk());
        mockMvc.perform(withCsrf(patch(membersUrl(fixture.tenant()) + "/" + addedMembershipId + "/reactivate")
                        .cookie(adminSession)))
                .andExpect(status().isOk());

        UUID ticketId = createTicket(userSession, fixture.tenant());
        mockMvc.perform(withCsrf(patch(ticketUrl(fixture.tenant(), ticketId))
                        .cookie(userSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Edited title\",\"description\":\"Sensitive ticket detail\","
                                + "\"category\":\"Access\",\"priority\":\"HIGH\"}")))
                .andExpect(status().isOk());
        mockMvc.perform(withCsrf(patch(ticketUrl(fixture.tenant(), ticketId) + "/assignment")
                        .cookie(adminSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"assignedMembershipId\":\"" + fixture.agentMembership().id() + "\"}")))
                .andExpect(status().isOk());
        mockMvc.perform(withCsrf(patch(ticketUrl(fixture.tenant(), ticketId) + "/release").cookie(agentSession)))
                .andExpect(status().isOk());
        mockMvc.perform(withCsrf(patch(ticketUrl(fixture.tenant(), ticketId) + "/status")
                        .cookie(agentSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"RESOLVED\"}")))
                .andExpect(status().isOk());
        mockMvc.perform(withCsrf(post(ticketUrl(fixture.tenant(), ticketId) + "/comments")
                        .cookie(userSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"PRIVATE-COMMENT-MUST-NOT-BE-AUDITED\","
                                + "\"visibility\":\"PUBLIC\"}")))
                .andExpect(status().isCreated());

        mockMvc.perform(get(auditUrl(fixture.tenant())).cookie(adminSession).queryParam("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(9))
                .andExpect(jsonPath("$.content.length()").value(2));
        MvcResult auditResult = mockMvc.perform(get(auditUrl(fixture.tenant())).cookie(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(9))
                .andExpect(jsonPath("$.content[?(@.actionType == 'TICKET_RESOLVED')]").exists())
                .andExpect(jsonPath("$.content[?(@.actionType == 'TICKET_ASSIGNED')]").exists())
                .andExpect(jsonPath("$.content[?(@.actionType == 'TICKET_RELEASED')]").exists())
                .andExpect(jsonPath("$.content[?(@.actionType == 'TICKET_EDITED')]").exists())
                .andExpect(jsonPath("$.content[?(@.actionType == 'TENANT_MEMBER_ADDED')]").exists())
                .andExpect(jsonPath("$.content[?(@.actionType == 'MEMBERSHIP_ROLE_CHANGED')]").exists())
                .andExpect(jsonPath("$.content[?(@.actionType == 'MEMBER_SUSPENDED')]").exists())
                .andExpect(jsonPath("$.content[?(@.actionType == 'MEMBER_REACTIVATED')]").exists())
                .andReturn();
        String auditJson = auditResult.getResponse().getContentAsString();
        assertFalse(auditJson.contains("Sensitive ticket detail"));
        assertFalse(auditJson.contains("PRIVATE-COMMENT-MUST-NOT-BE-AUDITED"));
        assertFalse(auditJson.contains(PASSWORD));
        assertTrue(auditJson.contains("changedFields"));
    }

    @Test
    void tenantAuditRolesAreRestrictedAndCrossTenantSelectorsAreNotFound() throws Exception {
        Fixture fixture = fixture();
        Tenant otherTenant = saveTenant();
        Cookie adminSession = login(fixture.admin());
        Cookie agentSession = login(fixture.agent());
        Cookie userSession = login(fixture.user());
        Cookie superAdminSession = login(fixture.superAdmin());
        UUID ticketId = createTicket(login(fixture.user()), fixture.tenant());
        mockMvc.perform(withCsrf(patch(ticketUrl(fixture.tenant(), ticketId) + "/status")
                        .cookie(agentSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"RESOLVED\"}")))
                .andExpect(status().isOk());

        mockMvc.perform(get(auditUrl(fixture.tenant())).cookie(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));
        mockMvc.perform(get(auditUrl(fixture.tenant())).cookie(agentSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[?(@.entityType == 'TICKET')]").exists());
        mockMvc.perform(get(auditUrl(fixture.tenant())).cookie(userSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(auditUrl(otherTenant)).cookie(adminSession))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(auditUrl(fixture.tenant())).cookie(superAdminSession))
                .andExpect(status().isNotFound());
    }

    @Test
    void platformAuditAndDashboardExposeOnlyAdministrativeMetadata() throws Exception {
        Fixture fixture = fixture();
        Cookie superAdminSession = login(fixture.superAdmin());
        UUID ticketId = createTicket(login(fixture.user()), fixture.tenant());
        mockMvc.perform(withCsrf(patch(ticketUrl(fixture.tenant(), ticketId) + "/status")
                        .cookie(login(fixture.agent()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"RESOLVED\"}")))
                .andExpect(status().isOk());
        tenantService.updateStatus(
                fixture.superAdmin().id(), fixture.tenant().id(), TenantStatus.SUSPENDED, Instant.now());
        tenantService.updateStatus(
                fixture.superAdmin().id(), fixture.tenant().id(), TenantStatus.ACTIVE, Instant.now());
        subscriptionManagementService.changePlan(
                fixture.superAdmin().id(),
                fixture.tenant().id(),
                fixture.subscription().id(),
                fixture.plan().id());

        MvcResult auditResult = mockMvc.perform(get("/api/v1/platform/audit-logs").cookie(superAdminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.actionType == 'TENANT_SUSPENDED')]").exists())
                .andExpect(jsonPath("$.content[?(@.actionType == 'TENANT_REACTIVATED')]").exists())
                .andExpect(jsonPath("$.content[?(@.actionType == 'SUBSCRIPTION_PLAN_CHANGED')]").exists())
                .andReturn();
        String auditJson = auditResult.getResponse().getContentAsString();
        assertFalse(auditJson.contains("Sample ticket title"));
        assertFalse(auditJson.contains("Ticket body should not appear in audit."));
        assertFalse(auditJson.contains("\"entityType\":\"TICKET\""));

        mockMvc.perform(get("/api/v1/platform/dashboard").cookie(superAdminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalTenants").value(1))
                .andExpect(jsonPath("$.activeTenants").value(1))
                .andExpect(jsonPath("$.suspendedTenants").value(0))
                .andExpect(jsonPath("$.totalSubscriptions").value(2))
                .andExpect(jsonPath("$.activeSubscriptions").value(1))
                .andExpect(jsonPath("$.totalRegisteredUsers").value(5));
        mockMvc.perform(get("/api/v1/platform/dashboard").cookie(login(fixture.user())))
                .andExpect(status().isForbidden());
    }

    @Test
    void tenantDashboardsReturnRoleSpecificAggregatesAndHandleEmptyData() throws Exception {
        Fixture fixture = fixture();
        Cookie adminSession = login(fixture.admin());
        Cookie agentSession = login(fixture.agent());
        Cookie userSession = login(fixture.user());
        UUID firstTicket = createTicket(userSession, fixture.tenant());
        UUID secondTicket = createTicket(login(fixture.secondUser()), fixture.tenant());
        mockMvc.perform(withCsrf(patch(ticketUrl(fixture.tenant(), firstTicket) + "/assignment")
                        .cookie(adminSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"assignedMembershipId\":\"" + fixture.agentMembership().id() + "\"}")))
                .andExpect(status().isOk());
        mockMvc.perform(withCsrf(patch(ticketUrl(fixture.tenant(), firstTicket) + "/status")
                        .cookie(agentSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"IN_PROGRESS\"}")))
                .andExpect(status().isOk());

        mockMvc.perform(get(dashboardUrl(fixture.tenant())).cookie(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalActiveMembers").value(4))
                .andExpect(jsonPath("$.ticketsByStatus.OPEN").value(1))
                .andExpect(jsonPath("$.ticketsByStatus.IN_PROGRESS").value(1))
                .andExpect(jsonPath("$.ticketsByPriority.MEDIUM").value(2))
                .andExpect(jsonPath("$.totalOpenTickets").value(2))
                .andExpect(jsonPath("$.openTicketQuotaUsed").value(2))
                .andExpect(jsonPath("$.openTicketQuotaMax").value(10))
                .andExpect(jsonPath("$.activeSubscription.planName").value(fixture.plan().name()));
        mockMvc.perform(get(dashboardUrl(fixture.tenant())).cookie(agentSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assignedTickets").value(1))
                .andExpect(jsonPath("$.unassignedTickets").value(1))
                .andExpect(jsonPath("$.ticketsByStatus.OPEN").value(1))
                .andExpect(jsonPath("$.recentlyUpdatedTickets[0].title").value("Sample ticket title"));
        mockMvc.perform(get(dashboardUrl(fixture.tenant())).cookie(userSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalTickets").value(1))
                .andExpect(jsonPath("$.ticketsByStatus.IN_PROGRESS").value(1))
                .andExpect(jsonPath("$.recentlyUpdatedTickets.length()").value(1));

        Fixture empty = fixtureWithoutSubscription();
        mockMvc.perform(get(dashboardUrl(empty.tenant())).cookie(login(empty.admin())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ticketsByStatus.OPEN").value(0))
                .andExpect(jsonPath("$.ticketsByPriority.LOW").value(0))
                .andExpect(jsonPath("$.totalOpenTickets").value(0))
                .andExpect(jsonPath("$.openTicketQuotaUsed").value(0))
                .andExpect(jsonPath("$.openTicketQuotaMax").value(0))
                .andExpect(jsonPath("$.activeSubscription").doesNotExist())
                .andExpect(jsonPath("$.recentActivity.length()").value(0));
    }

    @Test
    void sensitiveAuditMetadataKeysAreRejected() {
        org.junit.jupiter.api.Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> auditEventService.record(
                        UUID.randomUUID(),
                        null,
                        AuditAction.TENANT_CREATED,
                        "TENANT",
                        UUID.randomUUID(),
                        true,
                        Map.of("passwordHash", "must-not-be-recorded")));
    }

    @Test
    void subscriptionCreateCancelAndPlanChangesAreAudited() throws Exception {
        Fixture fixture = fixture();
        SubscriptionPlan secondPlan = savePlan(20);
        Cookie superAdminSession = login(fixture.superAdmin());
        TenantSubscription cancelled = subscriptionManagementService.cancel(
                fixture.superAdmin().id(),
                fixture.tenant().id(),
                fixture.subscription().id());
        TenantSubscription created = subscriptionManagementService.create(
                fixture.superAdmin().id(),
                fixture.tenant().id(),
                secondPlan.id(),
                Instant.now().minusSeconds(10),
                null);
        subscriptionManagementService.cancel(
                fixture.superAdmin().id(), fixture.tenant().id(), created.id());

        mockMvc.perform(get("/api/v1/platform/audit-logs").cookie(superAdminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.actionType == 'SUBSCRIPTION_CANCELLED')]").exists())
                .andExpect(jsonPath("$.content[?(@.actionType == 'SUBSCRIPTION_CREATED')]").exists());
        assertTrue(cancelled.id().equals(fixture.subscription().id()));
    }

    private Fixture fixture() throws Exception {
        User superAdmin = saveUser("super");
        User admin = saveUser("admin");
        User agent = saveUser("agent");
        User user = saveUser("user");
        User secondUser = saveUser("second");
        platformRoleAssignmentRepository.saveAndFlush(PlatformRoleAssignmentJpaEntity.fromDomain(
                new PlatformRoleAssignment(superAdmin.id(), PlatformRole.SUPER_ADMIN, Instant.now())));
        Tenant tenant = saveTenant();
        SubscriptionPlan plan = savePlan(10);
        TenantSubscription subscription = saveSubscription(tenant, plan);
        Membership adminMembership = saveMembership(admin, tenant, MembershipRole.TENANT_ADMIN);
        Membership agentMembership = saveMembership(agent, tenant, MembershipRole.AGENT_SUPPORT);
        saveMembership(user, tenant, MembershipRole.USER);
        saveMembership(secondUser, tenant, MembershipRole.USER);
        return new Fixture(superAdmin, admin, agent, user, secondUser, tenant, plan, subscription, adminMembership,
                agentMembership);
    }

    private Fixture fixtureWithoutSubscription() {
        User admin = saveUser("empty-admin");
        Tenant tenant = saveTenant();
        saveMembership(admin, tenant, MembershipRole.TENANT_ADMIN);
        return new Fixture(null, admin, null, null, null, tenant, null, null, null, null);
    }

    private User saveUser(String label) {
        User user = new User(
                UUID.randomUUID(),
                UUID.randomUUID() + "-" + label + "@example.test",
                "Dashboard " + label,
                new PasswordHash(passwordEncoder.encode(PASSWORD)),
                UserStatus.ACTIVE,
                0,
                Instant.now(),
                Instant.now());
        userRepository.saveAndFlush(UserJpaEntity.fromDomain(user));
        return user;
    }

    private Tenant saveTenant() {
        Instant now = Instant.now();
        Tenant tenant = new Tenant(
                UUID.randomUUID(), "Audit dashboard " + UUID.randomUUID(), TenantStatus.ACTIVE, now, now);
        return tenantRepository.saveAndFlush(TenantJpaEntity.fromDomain(tenant)).toDomain();
    }

    private SubscriptionPlan savePlan(int maxTickets) {
        Instant now = Instant.now();
        SubscriptionPlan plan = new SubscriptionPlan(
                UUID.randomUUID(),
                "Dashboard plan " + UUID.randomUUID(),
                "Dashboard test plan",
                BigDecimal.ZERO,
                "USD",
                BillingInterval.MONTHLY,
                maxTickets,
                20,
                Set.of(),
                SubscriptionPlanStatus.ACTIVE,
                now,
                now);
        planRepository.saveAndFlush(SubscriptionPlanJpaEntity.fromDomain(plan, Set.of()));
        return plan;
    }

    private TenantSubscription saveSubscription(Tenant tenant, SubscriptionPlan plan) {
        Instant now = Instant.now();
        TenantSubscription subscription = new TenantSubscription(
                UUID.randomUUID(),
                tenant.id(),
                plan.id(),
                TenantSubscriptionStatus.ACTIVE,
                now.minusSeconds(60),
                null,
                now,
                now);
        subscriptionRepository.saveAndFlush(TenantSubscriptionJpaEntity.fromDomain(subscription));
        return subscription;
    }

    private Membership saveMembership(User user, Tenant tenant, MembershipRole role) {
        Instant now = Instant.now();
        Membership membership =
                new Membership(UUID.randomUUID(), user.id(), tenant.id(), role, MembershipStatus.ACTIVE, now, now);
        membershipRepository.saveAndFlush(MembershipJpaEntity.fromDomain(membership));
        return membership;
    }

    private UUID createTicket(Cookie session, Tenant tenant) throws Exception {
        MvcResult result = mockMvc.perform(withCsrf(post(ticketsUrl(tenant))
                        .cookie(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Sample ticket title\","
                                + "\"description\":\"Ticket body should not appear in audit.\","
                                + "\"category\":\"Access\",\"priority\":\"MEDIUM\"}")))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readTree(result.getResponse().getContentAsByteArray())
                .get("id")
                .asText());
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
        return "/api/v1/tenants/" + tenant.id() + "/members";
    }

    private String ticketsUrl(Tenant tenant) {
        return "/api/v1/tenants/" + tenant.id() + "/tickets";
    }

    private String ticketUrl(Tenant tenant, UUID ticketId) {
        return ticketsUrl(tenant) + "/" + ticketId;
    }

    private String auditUrl(Tenant tenant) {
        return "/api/v1/tenants/" + tenant.id() + "/audit-logs";
    }

    private String dashboardUrl(Tenant tenant) {
        return "/api/v1/tenants/" + tenant.id() + "/dashboard";
    }

    private record Fixture(
            User superAdmin,
            User admin,
            User agent,
            User user,
            User secondUser,
            Tenant tenant,
            SubscriptionPlan plan,
            TenantSubscription subscription,
            Membership adminMembership,
            Membership agentMembership) {
    }
}
