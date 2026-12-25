package com.pfesaas.platform.notification.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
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
import com.pfesaas.platform.notification.persistence.NotificationRepository;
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
import com.pfesaas.platform.tenant.TenantService;
import com.pfesaas.platform.tenant.TenantStatus;
import com.pfesaas.platform.tenant.persistence.TenantJpaEntity;
import com.pfesaas.platform.tenant.persistence.TenantRepository;
import com.pfesaas.platform.tenant.security.TenantContext;
import com.pfesaas.platform.tenant.security.TenantContextTestSupport;
import com.pfesaas.platform.ticket.Ticket;
import com.pfesaas.platform.ticket.TicketManagementService;
import com.pfesaas.platform.ticket.TicketPriority;
import com.pfesaas.platform.ticket.TicketStatus;
import com.pfesaas.platform.ticket.persistence.TicketJpaEntity;
import com.pfesaas.platform.ticket.persistence.TicketRepository;
import jakarta.servlet.http.Cookie;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@EnabledIfEnvironmentVariable(named = "RUN_DATABASE_MIGRATION_TESTS", matches = "true")
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class NotificationIntegrationTest {

    private static final String PASSWORD = "very-secure-password-2026";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private UserRepository userRepository;
    @Autowired private TenantRepository tenantRepository;
    @Autowired private MembershipRepository membershipRepository;
    @Autowired private PlatformRoleAssignmentRepository platformRoleAssignmentRepository;
    @Autowired private SubscriptionPlanRepository planRepository;
    @Autowired private TenantSubscriptionRepository subscriptionRepository;
    @Autowired private TicketRepository ticketRepository;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private TenantService tenantService;
    @Autowired private TicketManagementService ticketManagementService;
    @Autowired private PlatformTransactionManager transactionManager;
    @Autowired private JdbcTemplate jdbcTemplate;

    @Test
    void publicCommentsNotifyCreatorButInternalCommentsAndSelfActivityDoNot() throws Exception {
        Fixture fixture = fixture();
        Cookie userSession = login(fixture.user());
        Cookie agentSession = login(fixture.agent());
        UUID ticketId = createTicket(userSession, fixture.tenant());

        addComment(agentSession, fixture.tenant(), ticketId, "PUBLIC-CONTENT-MUST-NOT-BE-COPIED", "PUBLIC")
                .andExpect(status().isCreated());
        addComment(agentSession, fixture.tenant(), ticketId, "INTERNAL-CONTENT-MUST-NOT-BE-COPIED", "INTERNAL")
                .andExpect(status().isCreated());
        addComment(userSession, fixture.tenant(), ticketId, "CREATOR-SELF-COMMENT", "PUBLIC")
                .andExpect(status().isCreated());

        MvcResult result = mockMvc.perform(get(notificationsUrl(fixture.tenant())).cookie(userSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].type").value("TICKET_COMMENT"))
                .andExpect(jsonPath("$.content[0].message")
                        .value("A new public comment was added to one of your tickets."))
                .andReturn();
        String response = result.getResponse().getContentAsString();
        org.junit.jupiter.api.Assertions.assertFalse(response.contains("PUBLIC-CONTENT-MUST-NOT-BE-COPIED"));
        org.junit.jupiter.api.Assertions.assertFalse(response.contains("INTERNAL-CONTENT-MUST-NOT-BE-COPIED"));
        mockMvc.perform(get(notificationsUrl(fixture.tenant())).cookie(login(fixture.otherUser())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
        mockMvc.perform(get(notificationsUrl(fixture.otherTenant())).cookie(login(fixture.otherTenantUser())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
        mockMvc.perform(get(notificationsUrl(fixture.tenant())).cookie(login(fixture.superAdmin())))
                .andExpect(status().isNotFound());
    }

    @Test
    void assignmentAndStatusEventsNotifyOtherUsersWithoutDuplicateOrSelfNotifications() throws Exception {
        Fixture fixture = fixture();
        Cookie userSession = login(fixture.user());
        Cookie adminSession = login(fixture.admin());
        Cookie agentSession = login(fixture.agent());
        UUID ticketId = createTicket(userSession, fixture.tenant());
        String assignment = "{\"assignedMembershipId\":\"" + fixture.agentMembership().id() + "\"}";

        mockMvc.perform(withCsrf(patch(ticketUrl(fixture.tenant(), ticketId) + "/assignment")
                        .cookie(adminSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(assignment)))
                .andExpect(status().isOk());
        mockMvc.perform(withCsrf(patch(ticketUrl(fixture.tenant(), ticketId) + "/assignment")
                        .cookie(adminSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(assignment)))
                .andExpect(status().isOk());
        mockMvc.perform(get(notificationsUrl(fixture.tenant()) + "/unread-count").cookie(agentSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(1));

        changeStatus(agentSession, fixture.tenant(), ticketId, "IN_PROGRESS").andExpect(status().isOk());
        changeStatus(agentSession, fixture.tenant(), ticketId, "RESOLVED").andExpect(status().isOk());
        mockMvc.perform(get(notificationsUrl(fixture.tenant()) + "/unread-count").cookie(userSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(2));
        changeStatus(userSession, fixture.tenant(), ticketId, "CLOSED").andExpect(status().isOk());
        mockMvc.perform(get(notificationsUrl(fixture.tenant()) + "/unread-count").cookie(userSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(2));
        mockMvc.perform(get(notificationsUrl(fixture.tenant()) + "/unread-count").cookie(agentSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(1));
    }

    @Test
    void recipientAndTenantScopeAndReadOperationsAreEnforced() throws Exception {
        Fixture fixture = fixture();
        Cookie userSession = login(fixture.user());
        Cookie agentSession = login(fixture.agent());
        UUID ticketId = createTicket(userSession, fixture.tenant());
        addComment(agentSession, fixture.tenant(), ticketId, "First comment.", "PUBLIC")
                .andExpect(status().isCreated());
        addComment(agentSession, fixture.tenant(), ticketId, "Second comment.", "PUBLIC")
                .andExpect(status().isCreated());

        MvcResult listResult = mockMvc.perform(get(notificationsUrl(fixture.tenant())).cookie(userSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].read").value(false))
                .andReturn();
        JsonNode content = objectMapper.readTree(listResult.getResponse().getContentAsByteArray()).get("content");
        UUID notificationId = UUID.fromString(content.get(0).get("id").asText());
        mockMvc.perform(get(notificationsUrl(fixture.tenant())).cookie(login(fixture.otherUser())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
        mockMvc.perform(withCsrf(patch(notificationUrl(fixture.tenant(), notificationId) + "/read")
                        .cookie(login(fixture.otherUser()))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Resource not found"));
        mockMvc.perform(withCsrf(patch(notificationUrl(fixture.otherTenant(), notificationId) + "/read")
                        .cookie(login(fixture.otherTenantUser()))))
                .andExpect(status().isNotFound());

        mockMvc.perform(withCsrf(patch(notificationUrl(fixture.tenant(), notificationId) + "/read")
                        .cookie(userSession)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.read").value(true));
        mockMvc.perform(get(notificationsUrl(fixture.tenant()) + "/unread-count").cookie(userSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(1));
        mockMvc.perform(withCsrf(patch(notificationsUrl(fixture.tenant()) + "/read-all").cookie(userSession)))
                .andExpect(status().isNoContent());
        mockMvc.perform(get(notificationsUrl(fixture.tenant()) + "/unread-count").cookie(userSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(0));
        mockMvc.perform(get(notificationsUrl(fixture.tenant())).cookie(userSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.read == false)]").doesNotExist());
    }

    @Test
    void suspendedTenantAllowsNotificationReadsButRejectsWrites() throws Exception {
        Fixture fixture = fixture();
        Cookie userSession = login(fixture.user());
        Cookie agentSession = login(fixture.agent());
        UUID ticketId = createTicket(userSession, fixture.tenant());
        addComment(agentSession, fixture.tenant(), ticketId, "Public comment.", "PUBLIC")
                .andExpect(status().isCreated());
        tenantService.updateStatus(
                fixture.superAdmin().id(), fixture.tenant().id(), TenantStatus.SUSPENDED, Instant.now());

        mockMvc.perform(get(notificationsUrl(fixture.tenant())).cookie(userSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));
        mockMvc.perform(withCsrf(patch(notificationsUrl(fixture.tenant()) + "/read-all").cookie(userSession)))
                .andExpect(status().isForbidden());
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void failedBusinessTransactionRollsBackItsNotification() {
        Fixture fixture = fixture();
        Instant now = Instant.now();
        Ticket ticket = new Ticket(
                UUID.randomUUID(),
                fixture.tenant().id(),
                fixture.userMembership().id(),
                "Rollback notification test",
                "Ticket body is not copied into notification text.",
                "Access",
                TicketPriority.LOW,
                TicketStatus.OPEN,
                now,
                now,
                null,
                null,
                null,
                null);
        ticketRepository.saveAndFlush(TicketJpaEntity.fromDomain(ticket));
        TenantContextTestSupport.setContext(new TenantContext(
                fixture.tenant().id(),
                fixture.agent().id(),
                fixture.agentMembership().role(),
                TenantStatus.ACTIVE));

        try {
            TransactionTemplate transaction = new TransactionTemplate(transactionManager);
            transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            assertThrows(RollbackRequestedException.class, () -> transaction.execute(status -> {
                ticketManagementService.changeStatus(ticket.id(), TicketStatus.IN_PROGRESS);
                throw new RollbackRequestedException();
            }));
            assertEquals(0, notificationRepository.countByTenantIdAndRecipientUserIdAndReadFalse(
                    fixture.tenant().id(), fixture.user().id()));
            assertEquals(
                    TicketStatus.OPEN,
                    ticketRepository.findByIdAndTenantId(ticket.id(), fixture.tenant().id())
                            .orElseThrow()
                            .toDomain()
                            .status());
        } finally {
            TenantContextTestSupport.clear();
            deleteFixture(fixture);
        }
    }

    private Fixture fixture() {
        User user = saveUser("creator");
        User agent = saveUser("agent");
        User admin = saveUser("admin");
        User otherUser = saveUser("other");
        User otherTenantUser = saveUser("other-tenant");
        User superAdmin = saveUser("platform-admin");
        Tenant tenant = saveTenant();
        Tenant otherTenant = saveTenant();
        SubscriptionPlan plan = savePlan();
        saveSubscription(tenant, plan);
        Membership userMembership = saveMembership(user, tenant, MembershipRole.USER);
        Membership agentMembership = saveMembership(agent, tenant, MembershipRole.AGENT_SUPPORT);
        Membership adminMembership = saveMembership(admin, tenant, MembershipRole.TENANT_ADMIN);
        Membership otherMembership = saveMembership(otherUser, tenant, MembershipRole.USER);
        Membership otherTenantMembership = saveMembership(otherTenantUser, otherTenant, MembershipRole.USER);
        Membership superAdminMembership = saveMembership(superAdmin, tenant, MembershipRole.USER);
        platformRoleAssignmentRepository.saveAndFlush(PlatformRoleAssignmentJpaEntity.fromDomain(
                new PlatformRoleAssignment(superAdmin.id(), PlatformRole.SUPER_ADMIN, Instant.now())));
        return new Fixture(
                user,
                agent,
                admin,
                otherUser,
                otherTenantUser,
                superAdmin,
                tenant,
                otherTenant,
                userMembership,
                agentMembership,
                adminMembership,
                otherMembership,
                otherTenantMembership,
                superAdminMembership,
                plan);
    }

    private User saveUser(String label) {
        Instant now = Instant.now();
        User user = new User(
                UUID.randomUUID(),
                UUID.randomUUID() + "-" + label + "@example.test",
                "Notification " + label,
                new PasswordHash(passwordEncoder.encode(PASSWORD)),
                UserStatus.ACTIVE,
                0,
                now,
                now);
        userRepository.saveAndFlush(UserJpaEntity.fromDomain(user));
        return user;
    }

    private Tenant saveTenant() {
        Instant now = Instant.now();
        Tenant tenant = new Tenant(
                UUID.randomUUID(), "Notification tenant " + UUID.randomUUID(), TenantStatus.ACTIVE, now, now);
        return tenantRepository.saveAndFlush(TenantJpaEntity.fromDomain(tenant)).toDomain();
    }

    private SubscriptionPlan savePlan() {
        Instant now = Instant.now();
        SubscriptionPlan plan = new SubscriptionPlan(
                UUID.randomUUID(),
                "Notification plan " + UUID.randomUUID(),
                "Notification integration fixture",
                BigDecimal.ZERO,
                "USD",
                BillingInterval.MONTHLY,
                20,
                20,
                Set.of(),
                SubscriptionPlanStatus.ACTIVE,
                now,
                now);
        planRepository.saveAndFlush(SubscriptionPlanJpaEntity.fromDomain(plan, Set.of()));
        return plan;
    }

    private void saveSubscription(Tenant tenant, SubscriptionPlan plan) {
        Instant now = Instant.now();
        TenantSubscription subscription = new TenantSubscription(
                UUID.randomUUID(),
                tenant.id(),
                plan.id(),
                TenantSubscriptionStatus.ACTIVE,
                now.minusSeconds(30),
                null,
                now,
                now);
        subscriptionRepository.saveAndFlush(TenantSubscriptionJpaEntity.fromDomain(subscription));
    }

    private Membership saveMembership(User user, Tenant tenant, MembershipRole role) {
        Instant now = Instant.now();
        Membership membership = new Membership(
                UUID.randomUUID(), user.id(), tenant.id(), role, MembershipStatus.ACTIVE, now, now);
        membershipRepository.saveAndFlush(MembershipJpaEntity.fromDomain(membership));
        return membership;
    }

    private UUID createTicket(Cookie session, Tenant tenant) throws Exception {
        MvcResult result = mockMvc.perform(withCsrf(post(ticketsUrl(tenant))
                        .cookie(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Ticket notification test\","
                                + "\"description\":\"A private description that must not be copied.\","
                                + "\"category\":\"Access\",\"priority\":\"MEDIUM\"}")))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(
                objectMapper.readTree(result.getResponse().getContentAsByteArray()).get("id").asText());
    }

    private org.springframework.test.web.servlet.ResultActions addComment(
            Cookie session, Tenant tenant, UUID ticketId, String content, String visibility) throws Exception {
        return mockMvc.perform(withCsrf(post(ticketUrl(tenant, ticketId) + "/comments")
                .cookie(session)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"" + content + "\",\"visibility\":\"" + visibility + "\"}")));
    }

    private org.springframework.test.web.servlet.ResultActions changeStatus(
            Cookie session, Tenant tenant, UUID ticketId, String status) throws Exception {
        return mockMvc.perform(withCsrf(patch(ticketUrl(tenant, ticketId) + "/status")
                .cookie(session)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"" + status + "\"}")));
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
        MvcResult result = mockMvc.perform(get("/api/v1/auth/csrf"))
                .andExpect(status().isNoContent())
                .andReturn();
        Cookie csrf = result.getResponse().getCookie("XSRF-TOKEN");
        return request.cookie(csrf).header("X-XSRF-TOKEN", csrf.getValue());
    }

    private String ticketsUrl(Tenant tenant) {
        return "/api/v1/tenants/" + tenant.id() + "/tickets";
    }

    private String ticketUrl(Tenant tenant, UUID ticketId) {
        return ticketsUrl(tenant) + "/" + ticketId;
    }

    private String notificationsUrl(Tenant tenant) {
        return "/api/v1/tenants/" + tenant.id() + "/notifications";
    }

    private String notificationUrl(Tenant tenant, UUID notificationId) {
        return notificationsUrl(tenant) + "/" + notificationId;
    }

    private void deleteFixture(Fixture fixture) {
        jdbcTemplate.update("DELETE FROM notifications WHERE tenant_id IN (?, ?)", fixture.tenant().id(),
                fixture.otherTenant().id());
        ticketRepository.deleteAll(ticketRepository.findAllByTenantId(fixture.tenant().id()));
        subscriptionRepository.deleteAll(
                subscriptionRepository.findAllByTenantIdOrderByCreatedAtAscIdAsc(fixture.tenant().id()));
        membershipRepository.deleteAllById(Set.of(
                fixture.userMembership().id(),
                fixture.agentMembership().id(),
                fixture.adminMembership().id(),
                fixture.otherMembership().id(),
                fixture.otherTenantMembership().id(),
                fixture.superAdminMembership().id()));
        platformRoleAssignmentRepository.deleteById(new com.pfesaas.platform.identity.persistence
                .PlatformRoleAssignmentId(fixture.superAdmin().id(), PlatformRole.SUPER_ADMIN));
        tenantRepository.deleteAllById(Set.of(fixture.tenant().id(), fixture.otherTenant().id()));
        planRepository.deleteById(fixture.plan().id());
        userRepository.deleteAllById(Set.of(
                fixture.user().id(),
                fixture.agent().id(),
                fixture.admin().id(),
                fixture.otherUser().id(),
                fixture.otherTenantUser().id(),
                fixture.superAdmin().id()));
    }

    private record Fixture(
            User user,
            User agent,
            User admin,
            User otherUser,
            User otherTenantUser,
            User superAdmin,
            Tenant tenant,
            Tenant otherTenant,
            Membership userMembership,
            Membership agentMembership,
            Membership adminMembership,
            Membership otherMembership,
            Membership otherTenantMembership,
            Membership superAdminMembership,
            SubscriptionPlan plan) {
    }

    private static final class RollbackRequestedException extends RuntimeException {
    }
}
