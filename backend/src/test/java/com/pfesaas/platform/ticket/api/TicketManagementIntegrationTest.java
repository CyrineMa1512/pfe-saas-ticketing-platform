package com.pfesaas.platform.ticket.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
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
import com.pfesaas.platform.subscription.TenantSubscriptionStatus;
import com.pfesaas.platform.subscription.persistence.SubscriptionPlanJpaEntity;
import com.pfesaas.platform.subscription.persistence.SubscriptionPlanRepository;
import com.pfesaas.platform.subscription.persistence.TenantSubscriptionJpaEntity;
import com.pfesaas.platform.subscription.persistence.TenantSubscriptionRepository;
import com.pfesaas.platform.tenant.Tenant;
import com.pfesaas.platform.tenant.TenantStatus;
import com.pfesaas.platform.tenant.persistence.TenantJpaEntity;
import com.pfesaas.platform.tenant.persistence.TenantRepository;
import com.pfesaas.platform.ticket.Ticket;
import com.pfesaas.platform.ticket.TicketComment;
import com.pfesaas.platform.ticket.TicketCommentVisibility;
import com.pfesaas.platform.ticket.TicketPriority;
import com.pfesaas.platform.ticket.TicketStatus;
import com.pfesaas.platform.ticket.persistence.TicketCommentJpaEntity;
import com.pfesaas.platform.ticket.persistence.TicketCommentRepository;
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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

@EnabledIfEnvironmentVariable(named = "RUN_DATABASE_MIGRATION_TESTS", matches = "true")
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TicketManagementIntegrationTest {

    private static final Instant CREATED_AT = Instant.parse("2026-01-01T00:00:00Z");
    private static final String PASSWORD = "very-secure-password-2026";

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
    private PlatformRoleAssignmentRepository platformRoleAssignmentRepository;

    @Autowired
    private SubscriptionPlanRepository planRepository;

    @Autowired
    private TenantSubscriptionRepository subscriptionRepository;

    @Autowired
    private TicketRepository ticketRepository;

    @Autowired
    private TicketCommentRepository commentRepository;

    @Test
    void userCreatesTicketUsingAuthenticatedMembershipAndAvailableQuota() throws Exception {
        User user = saveUser();
        Tenant tenant = saveTenant(5, SubscriptionPlanStatus.ACTIVE, null);
        Membership creatorMembership = saveMembership(user, tenant, MembershipRole.USER, MembershipStatus.ACTIVE);
        Cookie session = login(user);

        MvcResult result = mockMvc.perform(withCsrf(post(ticketsUrl(tenant))
                        .cookie(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(new CreateTicketRequest(
                                "Cannot sign in",
                                "The sign-in page returns an error.",
                                "Access",
                                TicketPriority.HIGH)))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("Cannot sign in"))
                .andExpect(jsonPath("$.priority").value("HIGH"))
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.tenantId").doesNotExist())
                .andExpect(jsonPath("$.creatorMembershipId").doesNotExist())
                .andReturn();

        TicketResponse response =
                objectMapper.readValue(result.getResponse().getContentAsByteArray(), TicketResponse.class);
        Ticket persisted = ticketRepository.findById(response.id()).orElseThrow().toDomain();
        assertEquals(tenant.id(), persisted.tenantId());
        assertEquals(creatorMembership.id(), persisted.creatorMembershipId());
    }

    @Test
    void ticketCreationRejectsReachedMissingExpiredAndInactiveSubscriptionQuotas() throws Exception {
        User user = saveUser();
        Cookie session = login(user);

        Tenant fullTenant = saveTenant(0, SubscriptionPlanStatus.ACTIVE, null);
        saveMembership(user, fullTenant, MembershipRole.USER, MembershipStatus.ACTIVE);
        postTicket(session, fullTenant, createRequest("Full quota", "Access"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("The open ticket quota for this tenant has been reached"));

        Tenant missingSubscriptionTenant = saveTenant(5, SubscriptionPlanStatus.ACTIVE, null);
        saveMembership(user, missingSubscriptionTenant, MembershipRole.USER, MembershipStatus.ACTIVE);
        subscriptionRepository.deleteAll(
                subscriptionRepository.findAllByTenantIdOrderByCreatedAtAscIdAsc(missingSubscriptionTenant.id()));
        postTicket(session, missingSubscriptionTenant, createRequest("No subscription", "Access"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("An active subscription is required for this operation"));

        Tenant expiredTenant =
                saveTenant(5, SubscriptionPlanStatus.ACTIVE, Instant.now().minusSeconds(1));
        saveMembership(user, expiredTenant, MembershipRole.USER, MembershipStatus.ACTIVE);
        postTicket(session, expiredTenant, createRequest("Expired", "Access"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("The tenant subscription has expired"));

        Tenant inactivePlanTenant = saveTenant(5, SubscriptionPlanStatus.INACTIVE, null);
        saveMembership(user, inactivePlanTenant, MembershipRole.USER, MembershipStatus.ACTIVE);
        postTicket(session, inactivePlanTenant, createRequest("Inactive plan", "Access"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("The tenant subscription plan is inactive"));
    }

    @Test
    void onlyTenantUsersCanCreateTickets() throws Exception {
        User agent = saveUser();
        User admin = saveUser();
        Tenant tenant = saveTenant(5, SubscriptionPlanStatus.ACTIVE, null);
        saveMembership(agent, tenant, MembershipRole.AGENT_SUPPORT, MembershipStatus.ACTIVE);
        saveMembership(admin, tenant, MembershipRole.TENANT_ADMIN, MembershipStatus.ACTIVE);
        Cookie agentSession = login(agent);
        Cookie adminSession = login(admin);

        postTicket(agentSession, tenant, createRequest("Agent create", "Access"))
                .andExpect(status().isForbidden());
        postTicket(adminSession, tenant, createRequest("Admin create", "Access"))
                .andExpect(status().isForbidden());
    }

    @Test
    void usersOnlyListAndViewTheirOwnTicketsWhileAgentsAndAdminsSeeTenantTickets() throws Exception {
        User firstUser = saveUser();
        User secondUser = saveUser();
        User agent = saveUser();
        User admin = saveUser();
        Tenant tenant = saveTenant(10, SubscriptionPlanStatus.ACTIVE, null);
        saveMembership(firstUser, tenant, MembershipRole.USER, MembershipStatus.ACTIVE);
        saveMembership(secondUser, tenant, MembershipRole.USER, MembershipStatus.ACTIVE);
        saveMembership(agent, tenant, MembershipRole.AGENT_SUPPORT, MembershipStatus.ACTIVE);
        saveMembership(admin, tenant, MembershipRole.TENANT_ADMIN, MembershipStatus.ACTIVE);
        Cookie firstSession = login(firstUser);
        Cookie secondSession = login(secondUser);
        Cookie agentSession = login(agent);
        Cookie adminSession = login(admin);

        UUID firstTicket = createTicket(firstSession, tenant, createRequest("First user's issue", "Access"));
        UUID secondTicket = createTicket(secondSession, tenant, createRequest("Second user's issue", "Hardware"));

        mockMvc.perform(get(ticketsUrl(tenant)).cookie(firstSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(firstTicket.toString()));
        mockMvc.perform(get(ticketUrl(tenant, firstTicket)).cookie(firstSession))
                .andExpect(status().isOk());
        mockMvc.perform(get(ticketUrl(tenant, secondTicket)).cookie(firstSession))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Resource not found"));

        for (Cookie managerSession : new Cookie[] {agentSession, adminSession}) {
            mockMvc.perform(get(ticketsUrl(tenant)).cookie(managerSession))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalElements").value(2));
            mockMvc.perform(get(ticketUrl(tenant, secondTicket)).cookie(managerSession))
                    .andExpect(status().isOk());
        }
    }

    @Test
    void crossTenantTicketReadsAndSuperAdminTicketAccessAreNotFound() throws Exception {
        User firstUser = saveUser();
        User secondUser = saveUser();
        User superAdmin = saveUser();
        Tenant firstTenant = saveTenant(5, SubscriptionPlanStatus.ACTIVE, null);
        Tenant secondTenant = saveTenant(5, SubscriptionPlanStatus.ACTIVE, null);
        saveMembership(firstUser, firstTenant, MembershipRole.USER, MembershipStatus.ACTIVE);
        saveMembership(secondUser, secondTenant, MembershipRole.USER, MembershipStatus.ACTIVE);
        platformRoleAssignmentRepository.saveAndFlush(PlatformRoleAssignmentJpaEntity.fromDomain(
                new PlatformRoleAssignment(superAdmin.id(), PlatformRole.SUPER_ADMIN, Instant.now())));
        Cookie firstSession = login(firstUser);
        Cookie secondSession = login(secondUser);
        Cookie superAdminSession = login(superAdmin);

        UUID foreignTicket = createTicket(secondSession, secondTenant, createRequest("Private ticket", "Privacy"));
        mockMvc.perform(get(ticketUrl(firstTenant, foreignTicket)).cookie(firstSession))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Resource not found"));
        mockMvc.perform(get(ticketsUrl(secondTenant)).cookie(firstSession))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(ticketsUrl(firstTenant)).cookie(superAdminSession))
                .andExpect(status().isNotFound());
    }

    @Test
    void suspendedTenantAllowsTicketReadsButRejectsTicketWrites() throws Exception {
        User user = saveUser();
        User agent = saveUser();
        Tenant tenant = saveTenant(5, SubscriptionPlanStatus.ACTIVE, null);
        saveMembership(user, tenant, MembershipRole.USER, MembershipStatus.ACTIVE);
        saveMembership(agent, tenant, MembershipRole.AGENT_SUPPORT, MembershipStatus.ACTIVE);
        Cookie userSession = login(user);
        Cookie agentSession = login(agent);
        UUID ticketId = createTicket(userSession, tenant, createRequest("Read-only tenant", "Access"));

        TenantJpaEntity tenantEntity = tenantRepository.findById(tenant.id()).orElseThrow();
        tenantEntity.updateStatus(TenantStatus.SUSPENDED, Instant.now());
        tenantRepository.saveAndFlush(tenantEntity);

        mockMvc.perform(get(ticketsUrl(tenant)).cookie(agentSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));
        mockMvc.perform(get(ticketUrl(tenant, ticketId)).cookie(userSession))
                .andExpect(status().isOk());
        postTicket(userSession, tenant, createRequest("Blocked", "Access"))
                .andExpect(status().isForbidden());
        patchStatus(agentSession, tenant, ticketId, TicketStatus.RESOLVED)
                .andExpect(status().isForbidden());
        patchAssignment(agentSession, tenant, ticketId, null).andExpect(status().isForbidden());
        postComment(agentSession, tenant, ticketId, "Blocked comment", TicketCommentVisibility.PUBLIC)
                .andExpect(status().isForbidden());
        mockMvc.perform(withCsrf(patch(ticketUrl(tenant, ticketId))
                        .cookie(agentSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\":\"Blocked\"}")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(ticketUrl(tenant, ticketId) + "/comments").cookie(userSession))
                .andExpect(status().isOk());
    }

    @Test
    void allAllowedLifecycleTransitionsWorkAndClosedTicketsAreFinal() throws Exception {
        User user = saveUser();
        User agent = saveUser();
        Tenant tenant = saveTenant(10, SubscriptionPlanStatus.ACTIVE, null);
        saveMembership(user, tenant, MembershipRole.USER, MembershipStatus.ACTIVE);
        saveMembership(agent, tenant, MembershipRole.AGENT_SUPPORT, MembershipStatus.ACTIVE);
        Cookie userSession = login(user);
        Cookie agentSession = login(agent);
        UUID ticketId = createTicket(userSession, tenant, createRequest("Lifecycle", "Hardware"));

        patchStatus(agentSession, tenant, ticketId, TicketStatus.IN_PROGRESS)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"));
        patchStatus(agentSession, tenant, ticketId, TicketStatus.OPEN)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OPEN"));
        patchStatus(agentSession, tenant, ticketId, TicketStatus.IN_PROGRESS)
                .andExpect(status().isOk());
        patchStatus(agentSession, tenant, ticketId, TicketStatus.RESOLVED)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resolvedAt").isNotEmpty());
        patchStatus(userSession, tenant, ticketId, TicketStatus.OPEN)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resolvedAt").doesNotExist());
        patchStatus(agentSession, tenant, ticketId, TicketStatus.IN_PROGRESS)
                .andExpect(status().isOk());
        patchStatus(agentSession, tenant, ticketId, TicketStatus.RESOLVED)
                .andExpect(status().isOk());
        patchStatus(userSession, tenant, ticketId, TicketStatus.CLOSED)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.closedAt").isNotEmpty())
                .andExpect(jsonPath("$.resolvedAt").isNotEmpty());
        patchStatus(agentSession, tenant, ticketId, TicketStatus.OPEN)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("The requested ticket status transition is not allowed"));
    }

    @Test
    void rejectsInvalidTransitionsAndUsersCannotResolveTheirOwnTickets() throws Exception {
        User user = saveUser();
        User agent = saveUser();
        Tenant tenant = saveTenant(5, SubscriptionPlanStatus.ACTIVE, null);
        saveMembership(user, tenant, MembershipRole.USER, MembershipStatus.ACTIVE);
        saveMembership(agent, tenant, MembershipRole.AGENT_SUPPORT, MembershipStatus.ACTIVE);
        Cookie userSession = login(user);
        Cookie agentSession = login(agent);
        UUID ticketId = createTicket(userSession, tenant, createRequest("Invalid transition", "Access"));

        patchStatus(agentSession, tenant, ticketId, TicketStatus.CLOSED)
                .andExpect(status().isConflict());
        patchStatus(userSession, tenant, ticketId, TicketStatus.RESOLVED)
                .andExpect(status().isForbidden());
        mockMvc.perform(get(ticketUrl(tenant, ticketId)).cookie(userSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OPEN"));
    }

    @Test
    void resolvingFreesCapacityAndReopeningChecksQuota() throws Exception {
        User firstUser = saveUser();
        User secondUser = saveUser();
        User agent = saveUser();
        User admin = saveUser();
        Tenant tenant = saveTenant(1, SubscriptionPlanStatus.ACTIVE, null);
        saveMembership(firstUser, tenant, MembershipRole.USER, MembershipStatus.ACTIVE);
        saveMembership(secondUser, tenant, MembershipRole.USER, MembershipStatus.ACTIVE);
        saveMembership(agent, tenant, MembershipRole.AGENT_SUPPORT, MembershipStatus.ACTIVE);
        Cookie firstSession = login(firstUser);
        Cookie secondSession = login(secondUser);
        Cookie agentSession = login(agent);

        UUID firstTicket = createTicket(firstSession, tenant, createRequest("First", "Access"));
        patchStatus(agentSession, tenant, firstTicket, TicketStatus.RESOLVED)
                .andExpect(status().isOk());
        createTicket(secondSession, tenant, createRequest("Second", "Hardware"));

        patchStatus(firstSession, tenant, firstTicket, TicketStatus.OPEN)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("The open ticket quota for this tenant has been reached"));
    }

    @Test
    void closingResolvedTicketKeepsQuotaAvailableForNewTicket() throws Exception {
        User firstUser = saveUser();
        User secondUser = saveUser();
        User agent = saveUser();
        Tenant tenant = saveTenant(1, SubscriptionPlanStatus.ACTIVE, null);
        saveMembership(firstUser, tenant, MembershipRole.USER, MembershipStatus.ACTIVE);
        saveMembership(secondUser, tenant, MembershipRole.USER, MembershipStatus.ACTIVE);
        saveMembership(agent, tenant, MembershipRole.AGENT_SUPPORT, MembershipStatus.ACTIVE);
        Cookie firstSession = login(firstUser);
        Cookie secondSession = login(secondUser);
        Cookie agentSession = login(agent);

        UUID ticketId = createTicket(firstSession, tenant, createRequest("Close me", "Access"));
        patchStatus(agentSession, tenant, ticketId, TicketStatus.RESOLVED)
                .andExpect(status().isOk());
        patchStatus(firstSession, tenant, ticketId, TicketStatus.CLOSED)
                .andExpect(status().isOk());
        postTicket(secondSession, tenant, createRequest("New capacity", "Hardware"))
                .andExpect(status().isCreated());
    }

    @Test
    void ticketFiltersPaginationAndDeterministicSortingWork() throws Exception {
        User user = saveUser();
        User agent = saveUser();
        Tenant tenant = saveTenant(10, SubscriptionPlanStatus.ACTIVE, null);
        saveMembership(user, tenant, MembershipRole.USER, MembershipStatus.ACTIVE);
        saveMembership(agent, tenant, MembershipRole.AGENT_SUPPORT, MembershipStatus.ACTIVE);
        Cookie userSession = login(user);
        Cookie agentSession = login(agent);

        UUID first = createTicket(
                userSession, tenant, new CreateTicketRequest("One", "Description one", "Hardware", TicketPriority.HIGH));
        createTicket(userSession, tenant, new CreateTicketRequest("Two", "Description two", "Access", TicketPriority.LOW));
        UUID third = createTicket(
                userSession, tenant, new CreateTicketRequest("Three", "Description three", "Hardware", TicketPriority.HIGH));

        mockMvc.perform(get(ticketsUrl(tenant))
                        .cookie(agentSession)
                        .queryParam("status", "OPEN")
                        .queryParam("priority", "HIGH")
                        .queryParam("category", "Hardware")
                        .queryParam("page", "0")
                        .queryParam("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.content.length()").value(1));

        MvcResult firstPage = mockMvc.perform(get(ticketsUrl(tenant))
                        .cookie(agentSession)
                        .queryParam("priority", "HIGH")
                        .queryParam("category", "Hardware")
                        .queryParam("page", "0")
                        .queryParam("size", "1"))
                .andExpect(status().isOk())
                .andReturn();
        MvcResult secondPage = mockMvc.perform(get(ticketsUrl(tenant))
                        .cookie(agentSession)
                        .queryParam("priority", "HIGH")
                        .queryParam("category", "Hardware")
                        .queryParam("page", "1")
                        .queryParam("size", "1"))
                .andExpect(status().isOk())
                .andReturn();
        TicketPageResponse pageOne =
                objectMapper.readValue(firstPage.getResponse().getContentAsByteArray(), TicketPageResponse.class);
        TicketPageResponse pageTwo =
                objectMapper.readValue(secondPage.getResponse().getContentAsByteArray(), TicketPageResponse.class);
        assertEquals(2, pageOne.totalElements());
        assertNotEquals(pageOne.content().get(0).id(), pageTwo.content().get(0).id());
        assertTrue(Set.of(first, third).contains(pageOne.content().get(0).id()));
    }

    @Test
    void tenantAdminCanAssignChangeAndRemoveOnlyActiveSameTenantAgents() throws Exception {
        User user = saveUser();
        User admin = saveUser();
        User firstAgent = saveUser();
        User secondAgent = saveUser();
        User suspendedAgent = saveUser();
        User foreignAgent = saveUser();
        Tenant tenant = saveTenant(10, SubscriptionPlanStatus.ACTIVE, null);
        Tenant foreignTenant = saveTenant(10, SubscriptionPlanStatus.ACTIVE, null);
        Membership userMembership = saveMembership(user, tenant, MembershipRole.USER, MembershipStatus.ACTIVE);
        saveMembership(admin, tenant, MembershipRole.TENANT_ADMIN, MembershipStatus.ACTIVE);
        Membership firstAgentMembership =
                saveMembership(firstAgent, tenant, MembershipRole.AGENT_SUPPORT, MembershipStatus.ACTIVE);
        Membership secondAgentMembership =
                saveMembership(secondAgent, tenant, MembershipRole.AGENT_SUPPORT, MembershipStatus.ACTIVE);
        saveMembership(suspendedAgent, tenant, MembershipRole.AGENT_SUPPORT, MembershipStatus.SUSPENDED);
        Membership foreignAgentMembership =
                saveMembership(foreignAgent, foreignTenant, MembershipRole.AGENT_SUPPORT, MembershipStatus.ACTIVE);
        Cookie userSession = login(user);
        Cookie adminSession = login(admin);
        Cookie agentSession = login(firstAgent);
        UUID ticketId = createTicket(userSession, tenant, createRequest("Assignment", "Access"));

        patchAssignment(adminSession, tenant, ticketId, foreignAgentMembership.id())
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Resource not found"));
        patchAssignment(adminSession, tenant, ticketId, firstAgentMembership.id())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assignedAgent.membershipId").value(firstAgentMembership.id().toString()))
                .andExpect(jsonPath("$.assignedAgent.email").value(firstAgent.email()));
        patchAssignment(adminSession, tenant, ticketId, secondAgentMembership.id())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assignedAgent.membershipId").value(secondAgentMembership.id().toString()));
        patchAssignment(adminSession, tenant, ticketId, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assignedAgent").doesNotExist())
                .andExpect(jsonPath("$.assignedAt").doesNotExist());
        patchAssignment(adminSession, tenant, ticketId,
                        membershipRepository.findByUserIdAndTenantId(suspendedAgent.id(), tenant.id())
                                .orElseThrow().toDomain().id())
                .andExpect(status().isConflict());
        patchAssignment(adminSession, tenant, ticketId, userMembership.id())
                .andExpect(status().isConflict());
        patchAssignment(userSession, tenant, ticketId, firstAgentMembership.id())
                .andExpect(status().isForbidden());
        patchAssignment(agentSession, tenant, ticketId, secondAgentMembership.id())
                .andExpect(status().isForbidden());
    }

    @Test
    void agentsCanClaimUnassignedTicketsAndReleaseOnlyTheirOwnAssignments() throws Exception {
        User user = saveUser();
        User firstAgent = saveUser();
        User secondAgent = saveUser();
        Tenant tenant = saveTenant(10, SubscriptionPlanStatus.ACTIVE, null);
        saveMembership(user, tenant, MembershipRole.USER, MembershipStatus.ACTIVE);
        Membership firstMembership =
                saveMembership(firstAgent, tenant, MembershipRole.AGENT_SUPPORT, MembershipStatus.ACTIVE);
        saveMembership(secondAgent, tenant, MembershipRole.AGENT_SUPPORT, MembershipStatus.ACTIVE);
        Cookie userSession = login(user);
        Cookie firstSession = login(firstAgent);
        Cookie secondSession = login(secondAgent);
        UUID ticketId = createTicket(userSession, tenant, createRequest("Claim", "Access"));

        mockMvc.perform(withCsrf(patch(ticketUrl(tenant, ticketId) + "/claim").cookie(firstSession)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assignedAgent.membershipId").value(firstMembership.id().toString()));
        mockMvc.perform(withCsrf(patch(ticketUrl(tenant, ticketId) + "/claim").cookie(secondSession)))
                .andExpect(status().isConflict());
        mockMvc.perform(withCsrf(patch(ticketUrl(tenant, ticketId) + "/release").cookie(secondSession)))
                .andExpect(status().isForbidden());
        mockMvc.perform(withCsrf(patch(ticketUrl(tenant, ticketId) + "/release").cookie(firstSession)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assignedAgent").doesNotExist());
    }

    @Test
    void commentsRespectVisibilityAndTicketOwnershipAndActivityIsRoleScoped() throws Exception {
        User user = saveUser();
        User otherUser = saveUser();
        User agent = saveUser();
        User admin = saveUser();
        Tenant tenant = saveTenant(10, SubscriptionPlanStatus.ACTIVE, null);
        saveMembership(user, tenant, MembershipRole.USER, MembershipStatus.ACTIVE);
        saveMembership(otherUser, tenant, MembershipRole.USER, MembershipStatus.ACTIVE);
        saveMembership(agent, tenant, MembershipRole.AGENT_SUPPORT, MembershipStatus.ACTIVE);
        saveMembership(admin, tenant, MembershipRole.TENANT_ADMIN, MembershipStatus.ACTIVE);
        Cookie userSession = login(user);
        Cookie otherSession = login(otherUser);
        Cookie agentSession = login(agent);
        Cookie adminSession = login(admin);
        UUID ticketId = createTicket(userSession, tenant, createRequest("Comments", "Access"));

        TicketCommentResponse userPublicComment = objectMapper.readValue(
                postComment(userSession, tenant, ticketId, "Public response", TicketCommentVisibility.PUBLIC)
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.author.email").value(user.email()))
                        .andReturn()
                        .getResponse()
                        .getContentAsByteArray(),
                TicketCommentResponse.class);
        postComment(userSession, tenant, ticketId, "Private note", TicketCommentVisibility.INTERNAL)
                .andExpect(status().isForbidden());
        postComment(agentSession, tenant, ticketId, "Internal note", TicketCommentVisibility.INTERNAL)
                .andExpect(status().isCreated());
        TicketCommentResponse agentPublicComment = objectMapper.readValue(
                postComment(agentSession, tenant, ticketId, "Agent reply", TicketCommentVisibility.PUBLIC)
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsByteArray(),
                TicketCommentResponse.class);
        TicketCommentResponse adminInternalComment = objectMapper.readValue(
                postComment(adminSession, tenant, ticketId, "Admin internal note", TicketCommentVisibility.INTERNAL)
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsByteArray(),
                TicketCommentResponse.class);

        MvcResult userComments = mockMvc.perform(get(ticketUrl(tenant, ticketId) + "/comments")
                        .cookie(userSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].visibility").value("PUBLIC"))
                .andReturn();
        assertTrue(!userComments.getResponse().getContentAsString().contains("Internal note"));
        mockMvc.perform(get(ticketUrl(tenant, ticketId) + "/comments").cookie(agentSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(4));
        mockMvc.perform(get(ticketUrl(tenant, ticketId) + "/comments").cookie(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(4));
        mockMvc.perform(get(ticketUrl(tenant, ticketId) + "/comments")
                        .cookie(agentSession)
                        .queryParam("page", "0")
                        .queryParam("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.totalElements").value(4));
        mockMvc.perform(get(ticketUrl(tenant, ticketId) + "/comments").cookie(otherSession))
                .andExpect(status().isNotFound());
        TicketResponse userTicket = objectMapper.readValue(
                mockMvc.perform(get(ticketUrl(tenant, ticketId)).cookie(userSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.commentCount").value(2))
                        .andReturn()
                        .getResponse()
                        .getContentAsByteArray(),
                TicketResponse.class);
        TicketResponse agentTicket = objectMapper.readValue(
                mockMvc.perform(get(ticketUrl(tenant, ticketId)).cookie(agentSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.commentCount").value(4))
                        .andReturn()
                        .getResponse()
                        .getContentAsByteArray(),
                TicketResponse.class);
        assertEquals(agentPublicComment.createdAt(), userTicket.lastActivityAt());
        assertEquals(adminInternalComment.createdAt(), agentTicket.lastActivityAt());
        assertTrue(agentTicket.lastActivityAt().isAfter(userPublicComment.createdAt()));
    }

    @Test
    void ticketEditingIsRoleRestrictedAndClosedTicketsCannotBeChanged() throws Exception {
        User user = saveUser();
        User otherUser = saveUser();
        User agent = saveUser();
        User admin = saveUser();
        Tenant tenant = saveTenant(10, SubscriptionPlanStatus.ACTIVE, null);
        saveMembership(user, tenant, MembershipRole.USER, MembershipStatus.ACTIVE);
        saveMembership(otherUser, tenant, MembershipRole.USER, MembershipStatus.ACTIVE);
        saveMembership(agent, tenant, MembershipRole.AGENT_SUPPORT, MembershipStatus.ACTIVE);
        Membership agentMembership =
                membershipRepository.findByUserIdAndTenantId(agent.id(), tenant.id()).orElseThrow().toDomain();
        saveMembership(admin, tenant, MembershipRole.TENANT_ADMIN, MembershipStatus.ACTIVE);
        Cookie userSession = login(user);
        Cookie otherSession = login(otherUser);
        Cookie agentSession = login(agent);
        Cookie adminSession = login(admin);
        UUID ticketId = createTicket(userSession, tenant, createRequest("Before edit", "Access"));

        mockMvc.perform(withCsrf(patch(ticketUrl(tenant, ticketId))
                        .cookie(userSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"After edit\",\"description\":\"Updated description\","
                                + "\"category\":\"Network\",\"priority\":\"URGENT\"}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("After edit"))
                .andExpect(jsonPath("$.category").value("Network"))
                .andExpect(jsonPath("$.priority").value("URGENT"))
                .andExpect(jsonPath("$.status").value("OPEN"));
        mockMvc.perform(withCsrf(patch(ticketUrl(tenant, ticketId))
                        .cookie(otherSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Not allowed\"}")))
                .andExpect(status().isNotFound());
        mockMvc.perform(withCsrf(patch(ticketUrl(tenant, ticketId))
                        .cookie(agentSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Agent title\"}")))
                .andExpect(status().isForbidden());
        mockMvc.perform(withCsrf(patch(ticketUrl(tenant, ticketId))
                        .cookie(agentSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\":\"Agent category\",\"priority\":\"HIGH\"}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.category").value("Agent category"));
        mockMvc.perform(withCsrf(patch(ticketUrl(tenant, ticketId))
                        .cookie(adminSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\":\"Admin category\"}")))
                .andExpect(status().isOk());

        patchStatus(agentSession, tenant, ticketId, TicketStatus.RESOLVED).andExpect(status().isOk());
        patchStatus(agentSession, tenant, ticketId, TicketStatus.CLOSED).andExpect(status().isOk());
        mockMvc.perform(withCsrf(patch(ticketUrl(tenant, ticketId))
                        .cookie(agentSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\":\"Closed\"}")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Closed tickets cannot be changed"));
        patchAssignment(adminSession, tenant, ticketId, agentMembership.id())
                .andExpect(status().isConflict());
        postComment(agentSession, tenant, ticketId, "Cannot comment after close", TicketCommentVisibility.PUBLIC)
                .andExpect(status().isConflict());
    }

    @Test
    void searchFiltersAndSortingRemainTenantAndCreatorScoped() throws Exception {
        User firstUser = saveUser();
        User secondUser = saveUser();
        User agent = saveUser();
        User admin = saveUser();
        Tenant tenant = saveTenant(10, SubscriptionPlanStatus.ACTIVE, null);
        saveMembership(firstUser, tenant, MembershipRole.USER, MembershipStatus.ACTIVE);
        saveMembership(secondUser, tenant, MembershipRole.USER, MembershipStatus.ACTIVE);
        Membership agentMembership =
                saveMembership(agent, tenant, MembershipRole.AGENT_SUPPORT, MembershipStatus.ACTIVE);
        saveMembership(admin, tenant, MembershipRole.TENANT_ADMIN, MembershipStatus.ACTIVE);
        Cookie firstSession = login(firstUser);
        Cookie secondSession = login(secondUser);
        Cookie agentSession = login(agent);
        Cookie adminSession = login(admin);
        UUID firstTicket = createTicket(firstSession,
                tenant,
                new CreateTicketRequest("Network outage", "Router packet loss", "Network", TicketPriority.HIGH));
        UUID secondTicket = createTicket(firstSession,
                tenant,
                new CreateTicketRequest("Printer issue", "Paper feed jam", "Hardware", TicketPriority.LOW));
        createTicket(secondSession,
                tenant,
                new CreateTicketRequest("Network account", "Network credentials", "Access", TicketPriority.URGENT));
        patchAssignment(adminSession, tenant, firstTicket, agentMembership.id());

        mockMvc.perform(get(ticketsUrl(tenant)).cookie(agentSession)
                        .queryParam("search", "router")
                        .queryParam("category", "Network")
                        .queryParam("assignedAgentMembershipId", agentMembership.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(firstTicket.toString()));
        mockMvc.perform(get(ticketsUrl(tenant)).cookie(firstSession).queryParam("search", "credentials"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
        mockMvc.perform(get(ticketsUrl(tenant)).cookie(agentSession)
                        .queryParam("sortBy", "priority")
                        .queryParam("direction", "desc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].priority").value("URGENT"));
        mockMvc.perform(get(ticketsUrl(tenant)).cookie(agentSession)
                        .queryParam("sortBy", "updatedAt")
                        .queryParam("direction", "desc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(firstTicket.toString()));
        mockMvc.perform(get(ticketsUrl(tenant)).cookie(agentSession).queryParam("sortBy", "unknown"))
                .andExpect(status().isBadRequest());
        assertNotEquals(firstTicket, secondTicket);
    }

    @Test
    void invalidPaginationAndTicketFieldsReturnBadRequest() throws Exception {
        User user = saveUser();
        Tenant tenant = saveTenant(5, SubscriptionPlanStatus.ACTIVE, null);
        saveMembership(user, tenant, MembershipRole.USER, MembershipStatus.ACTIVE);
        Cookie session = login(user);

        mockMvc.perform(get(ticketsUrl(tenant)).cookie(session).queryParam("size", "101"))
                .andExpect(status().isBadRequest());
        postTicket(session, tenant, new CreateTicketRequest("", "Description", "Access", TicketPriority.LOW))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unauthenticatedTicketRequestsReturnUnauthorized() throws Exception {
        Tenant tenant = saveTenant(5, SubscriptionPlanStatus.ACTIVE, null);

        mockMvc.perform(get(ticketsUrl(tenant))).andExpect(status().isUnauthorized());
        mockMvc.perform(withCsrf(post(ticketsUrl(tenant))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(createRequest("Anonymous", "Access")))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void databaseRejectsCreatorMembershipFromAnotherTenant() {
        User secondUser = saveUser();
        Tenant firstTenant = saveTenant(5, SubscriptionPlanStatus.ACTIVE, null);
        Tenant secondTenant = saveTenant(5, SubscriptionPlanStatus.ACTIVE, null);
        Membership foreignMembership =
                saveMembership(secondUser, secondTenant, MembershipRole.USER, MembershipStatus.ACTIVE);
        Instant now = Instant.now();
        Ticket mismatchedTicket = new Ticket(
                UUID.randomUUID(),
                firstTenant.id(),
                foreignMembership.id(),
                "Tenant mismatch",
                "The database must reject this ticket.",
                "Access",
                TicketPriority.LOW,
                TicketStatus.OPEN,
                now,
                now,
                null,
                null,
                null,
                null);

        assertThrows(
                DataIntegrityViolationException.class,
                () -> ticketRepository.saveAndFlush(TicketJpaEntity.fromDomain(mismatchedTicket)));
    }

    @Test
    void databaseRejectsCommentAuthorFromAnotherTenant() throws Exception {
        User creator = saveUser();
        User foreignUser = saveUser();
        Tenant tenant = saveTenant(5, SubscriptionPlanStatus.ACTIVE, null);
        Tenant foreignTenant = saveTenant(5, SubscriptionPlanStatus.ACTIVE, null);
        saveMembership(creator, tenant, MembershipRole.USER, MembershipStatus.ACTIVE);
        Membership foreignMembership =
                saveMembership(foreignUser, foreignTenant, MembershipRole.AGENT_SUPPORT, MembershipStatus.ACTIVE);
        Cookie session = login(creator);
        UUID ticketId = createTicket(session, tenant, createRequest("Integrity", "Access"));
        Instant now = Instant.now();
        TicketComment mismatchedComment = new TicketComment(
                UUID.randomUUID(),
                tenant.id(),
                ticketId,
                foreignMembership.id(),
                "The database must reject a foreign tenant author.",
                TicketCommentVisibility.PUBLIC,
                now,
                now);

        assertThrows(
                DataIntegrityViolationException.class,
                () -> commentRepository.saveAndFlush(TicketCommentJpaEntity.fromDomain(mismatchedComment)));
    }

    private ResultActions postTicket(Cookie session, Tenant tenant, CreateTicketRequest request) throws Exception {
        return mockMvc.perform(withCsrf(post(ticketsUrl(tenant))
                        .cookie(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(request))));
    }

    private ResultActions patchAssignment(Cookie session, Tenant tenant, UUID ticketId, UUID membershipId)
            throws Exception {
        return mockMvc.perform(withCsrf(patch(ticketUrl(tenant, ticketId) + "/assignment")
                .cookie(session)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsBytes(new ChangeTicketAssignmentRequest(membershipId)))));
    }

    private ResultActions postComment(
            Cookie session,
            Tenant tenant,
            UUID ticketId,
            String content,
            TicketCommentVisibility visibility) throws Exception {
        return mockMvc.perform(withCsrf(post(ticketUrl(tenant, ticketId) + "/comments")
                .cookie(session)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsBytes(new AddTicketCommentRequest(content, visibility)))));
    }

    private UUID createTicket(Cookie session, Tenant tenant, CreateTicketRequest request) throws Exception {
        MvcResult result = postTicket(session, tenant, request)
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readValue(result.getResponse().getContentAsByteArray(), TicketResponse.class).id();
    }

    private ResultActions patchStatus(
            Cookie session, Tenant tenant, UUID ticketId, TicketStatus status) throws Exception {
        return mockMvc.perform(withCsrf(patch(ticketUrl(tenant, ticketId) + "/status")
                .cookie(session)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsBytes(new ChangeTicketStatusRequest(status)))));
    }

    private CreateTicketRequest createRequest(String title, String category) {
        return new CreateTicketRequest(title, "Issue description for " + title, category, TicketPriority.MEDIUM);
    }

    private User saveUser() {
        User user = new User(
                UUID.randomUUID(),
                UUID.randomUUID() + "@example.test",
                "Ticket User",
                new PasswordHash(passwordEncoder.encode(PASSWORD)),
                UserStatus.ACTIVE,
                0,
                CREATED_AT,
                CREATED_AT);
        userRepository.saveAndFlush(UserJpaEntity.fromDomain(user));
        return user;
    }

    private Tenant saveTenant(int maxOpenTickets, SubscriptionPlanStatus planStatus, Instant endAt) {
        UUID tenantId = UUID.randomUUID();
        Tenant tenant = new Tenant(tenantId, "Ticket tenant " + tenantId, TenantStatus.ACTIVE, CREATED_AT, CREATED_AT);
        tenantRepository.saveAndFlush(TenantJpaEntity.fromDomain(tenant));
        Instant now = Instant.now();
        SubscriptionPlan plan = new SubscriptionPlan(
                UUID.randomUUID(),
                "Ticket plan " + UUID.randomUUID(),
                "Plan used by ticket integration tests",
                BigDecimal.ZERO,
                "USD",
                BillingInterval.MONTHLY,
                maxOpenTickets,
                100,
                Set.of(),
                planStatus,
                CREATED_AT,
                CREATED_AT);
        planRepository.saveAndFlush(SubscriptionPlanJpaEntity.fromDomain(plan, Set.of()));
        Instant startAt = endAt != null && !endAt.isAfter(now)
                ? endAt.minusSeconds(60)
                : now.minusSeconds(60);
        TenantSubscription subscription = new TenantSubscription(
                UUID.randomUUID(),
                tenantId,
                plan.id(),
                TenantSubscriptionStatus.ACTIVE,
                startAt,
                endAt,
                CREATED_AT,
                CREATED_AT);
        subscriptionRepository.saveAndFlush(TenantSubscriptionJpaEntity.fromDomain(subscription));
        return tenant;
    }

    private Membership saveMembership(
            User user, Tenant tenant, MembershipRole role, MembershipStatus status) {
        Membership membership =
                new Membership(UUID.randomUUID(), user.id(), tenant.id(), role, status, CREATED_AT, CREATED_AT);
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

    private String ticketsUrl(Tenant tenant) {
        return "/api/v1/tenants/" + tenant.id() + "/tickets";
    }

    private String ticketUrl(Tenant tenant, UUID ticketId) {
        return ticketsUrl(tenant) + "/" + ticketId;
    }
}
