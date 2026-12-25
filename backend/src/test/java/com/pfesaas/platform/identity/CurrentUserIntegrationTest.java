package com.pfesaas.platform.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pfesaas.platform.identity.auth.api.LoginRequest;
import com.pfesaas.platform.identity.PlatformRoleAssignment;
import com.pfesaas.platform.identity.persistence.PlatformRoleAssignmentJpaEntity;
import com.pfesaas.platform.identity.persistence.PlatformRoleAssignmentRepository;
import com.pfesaas.platform.identity.persistence.UserJpaEntity;
import com.pfesaas.platform.identity.persistence.UserRepository;
import com.pfesaas.platform.membership.Membership;
import com.pfesaas.platform.membership.MembershipRole;
import com.pfesaas.platform.membership.MembershipStatus;
import com.pfesaas.platform.membership.persistence.MembershipJpaEntity;
import com.pfesaas.platform.membership.persistence.MembershipRepository;
import com.pfesaas.platform.tenant.Tenant;
import com.pfesaas.platform.tenant.TenantStatus;
import com.pfesaas.platform.tenant.persistence.TenantJpaEntity;
import com.pfesaas.platform.tenant.persistence.TenantRepository;
import jakarta.servlet.http.Cookie;
import java.time.Instant;
import java.util.List;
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
class CurrentUserIntegrationTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");
    private static final String PASSWORD = "very-secure-password-2026";
    private static final String ME_URL = "/api/v1/auth/me";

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

    @Test
    void authenticatedUserWithOneMembershipReturnsAccountAndMembership() throws Exception {
        User user = saveUser();
        Tenant tenant = saveTenant("Acme Corp", TenantStatus.ACTIVE);
        saveMembership(user, tenant, MembershipRole.TENANT_ADMIN, MembershipStatus.ACTIVE, NOW, NOW);
        Cookie session = login(user);

        mockMvc.perform(get(ME_URL).cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(user.id().toString()))
                .andExpect(jsonPath("$.email").value(user.email()))
                .andExpect(jsonPath("$.displayName").value(user.displayName()))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.platformRoles").isEmpty())
                .andExpect(jsonPath("$.memberships").isArray())
                .andExpect(jsonPath("$.memberships.length()").value(1))
                .andExpect(jsonPath("$.memberships[0].tenantId").value(tenant.id().toString()))
                .andExpect(jsonPath("$.memberships[0].tenantName").value("Acme Corp"))
                .andExpect(jsonPath("$.memberships[0].membershipRole").value("TENANT_ADMIN"))
                .andExpect(jsonPath("$.memberships[0].membershipStatus").value("ACTIVE"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.sessionId").doesNotExist());
    }

    @Test
    void authenticatedUserWithMultipleMembershipsReturnsAllMemberships() throws Exception {
        User user = saveUser();
        Tenant firstTenant = saveTenant("First Tenant", TenantStatus.ACTIVE);
        Tenant secondTenant = saveTenant("Second Tenant", TenantStatus.SUSPENDED);
        saveMembership(user, firstTenant, MembershipRole.USER, MembershipStatus.ACTIVE, NOW, NOW);
        saveMembership(user, secondTenant, MembershipRole.AGENT_SUPPORT, MembershipStatus.SUSPENDED, NOW.plusSeconds(1), NOW.plusSeconds(1));
        Cookie session = login(user);

        mockMvc.perform(get(ME_URL).cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.memberships.length()").value(2))
                .andExpect(jsonPath("$.memberships[0].tenantName").value("First Tenant"))
                .andExpect(jsonPath("$.memberships[0].membershipRole").value("USER"))
                .andExpect(jsonPath("$.memberships[0].membershipStatus").value("ACTIVE"))
                .andExpect(jsonPath("$.memberships[1].tenantName").value("Second Tenant"))
                .andExpect(jsonPath("$.memberships[1].membershipRole").value("AGENT_SUPPORT"))
                .andExpect(jsonPath("$.memberships[1].membershipStatus").value("SUSPENDED"));
    }

    @Test
    void userWithNoMembershipsReturnsEmptyMembershipsList() throws Exception {
        User user = saveUser();
        Cookie session = login(user);

        mockMvc.perform(get(ME_URL).cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(user.id().toString()))
                .andExpect(jsonPath("$.email").value(user.email()))
                .andExpect(jsonPath("$.platformRoles").isEmpty())
                .andExpect(jsonPath("$.memberships").isArray())
                .andExpect(jsonPath("$.memberships.length()").value(0));
    }

    @Test
    void superAdminReturnsPlatformRole() throws Exception {
        User superAdmin = saveUser();
        grantSuperAdmin(superAdmin);
        Cookie session = login(superAdmin);

        mockMvc.perform(get(ME_URL).cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(superAdmin.id().toString()))
                .andExpect(jsonPath("$.platformRoles").isArray())
                .andExpect(jsonPath("$.platformRoles.length()").value(1))
                .andExpect(jsonPath("$.platformRoles[0]").value("SUPER_ADMIN"));
    }

    @Test
    void unauthenticatedRequestReturnsUnauthorized() throws Exception {
        mockMvc.perform(get(ME_URL)).andExpect(status().isUnauthorized());
    }

    @Test
    void userCannotRetrieveAnotherUsersInformation() throws Exception {
        User owner = saveUser();
        User other = saveUser();
        Tenant tenant = saveTenant("Shared Tenant", TenantStatus.ACTIVE);
        saveMembership(owner, tenant, MembershipRole.TENANT_ADMIN, MembershipStatus.ACTIVE, NOW, NOW);
        saveMembership(other, tenant, MembershipRole.USER, MembershipStatus.ACTIVE, NOW, NOW);
        Cookie ownerSession = login(owner);

        mockMvc.perform(get(ME_URL).cookie(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(owner.id().toString()))
                .andExpect(jsonPath("$.email").value(owner.email()))
                .andExpect(jsonPath("$.memberships.length()").value(1))
                .andExpect(jsonPath("$.memberships[0].tenantName").value("Shared Tenant"))
                .andExpect(jsonPath("$.memberships[0].membershipRole").value("TENANT_ADMIN"));
    }

    private User saveUser() {
        User user = new User(
                UUID.randomUUID(),
                UUID.randomUUID() + "@example.test",
                "Current User",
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

    private Tenant saveTenant(String name, TenantStatus status) {
        Tenant tenant = new Tenant(UUID.randomUUID(), name, status, NOW, NOW);
        tenantRepository.saveAndFlush(TenantJpaEntity.fromDomain(tenant));
        return tenant;
    }

    private void saveMembership(User user, Tenant tenant, MembershipRole role, MembershipStatus status, Instant createdAt, Instant updatedAt) {
        Membership membership = new Membership(
                UUID.randomUUID(), user.id(), tenant.id(), role, status, createdAt, updatedAt);
        membershipRepository.saveAndFlush(MembershipJpaEntity.fromDomain(membership));
    }

    private Cookie login(User user) throws Exception {
        MvcResult result = mockMvc.perform(withCsrf(post("/api/v1/auth/login"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(
                                new LoginRequest(user.email(), PASSWORD))))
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
}
