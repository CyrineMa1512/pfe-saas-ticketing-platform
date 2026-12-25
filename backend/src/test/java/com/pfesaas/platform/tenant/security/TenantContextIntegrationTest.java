package com.pfesaas.platform.tenant.security;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pfesaas.platform.identity.PasswordHash;
import com.pfesaas.platform.identity.PlatformRole;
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
import com.pfesaas.platform.tenant.Tenant;
import com.pfesaas.platform.tenant.TenantStatus;
import com.pfesaas.platform.tenant.persistence.TenantJpaEntity;
import com.pfesaas.platform.tenant.persistence.TenantRepository;
import jakarta.servlet.http.Cookie;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@EnabledIfEnvironmentVariable(named = "RUN_DATABASE_MIGRATION_TESTS", matches = "true")
@SpringBootTest
@AutoConfigureMockMvc
@Import(TenantContextIntegrationTest.ProbeConfiguration.class)
@Transactional
class TenantContextIntegrationTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");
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

    @AfterEach
    void clearTenantContext() {
        TenantContextHolder.clear();
    }

    @Test
    void activeMemberEstablishesContextFromRouteAndHeaderAndContextIsCleared() throws Exception {
        User user = saveUser();
        Tenant tenant = saveTenant(TenantStatus.ACTIVE);
        saveMembership(user, tenant, MembershipRole.TENANT_ADMIN, MembershipStatus.ACTIVE);
        Cookie session = login(user);

        mockMvc.perform(get(tenantRoute(tenant)).cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tenantId").value(tenant.id().toString()))
                .andExpect(jsonPath("$.role").value("TENANT_ADMIN"))
                .andExpect(jsonPath("$.tenantAdmin").value(true))
                .andExpect(jsonPath("$.agentSupport").value(false))
                .andExpect(jsonPath("$.tenantUser").value(false))
                .andExpect(jsonPath("$.platformSuperAdmin").value(false));
        assertNull(TenantContextHolder.getContext());

        mockMvc.perform(get("/api/v1/context-probe")
                        .cookie(session)
                        .header(TenantContextFilter.TENANT_ID_HEADER, tenant.id()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tenantId").value(tenant.id().toString()));
        assertNull(TenantContextHolder.getContext());
    }

    @Test
    void unauthenticatedRequestCannotEstablishTenantContext() throws Exception {
        Tenant tenant = saveTenant(TenantStatus.ACTIVE);

        mockMvc.perform(get(tenantRoute(tenant)))
                .andExpect(status().isUnauthorized());
        assertNull(TenantContextHolder.getContext());
    }

    @Test
    void userWithoutMembershipCannotEstablishContextAndGetsNotFound() throws Exception {
        User user = saveUser();
        Tenant tenant = saveTenant(TenantStatus.ACTIVE);
        Cookie session = login(user);

        mockMvc.perform(get(tenantRoute(tenant)).cookie(session))
                .andExpect(status().isNotFound());
        assertNull(TenantContextHolder.getContext());
    }

    @Test
    void suspendedMembershipCannotEstablishTenantContext() throws Exception {
        User user = saveUser();
        Tenant tenant = saveTenant(TenantStatus.ACTIVE);
        saveMembership(user, tenant, MembershipRole.USER, MembershipStatus.SUSPENDED);
        Cookie session = login(user);

        mockMvc.perform(get(tenantRoute(tenant)).cookie(session))
                .andExpect(status().isNotFound());
        assertNull(TenantContextHolder.getContext());
    }

    @Test
    void tenantAUserCannotSelectTenantB() throws Exception {
        User user = saveUser();
        Tenant tenantA = saveTenant(TenantStatus.ACTIVE);
        Tenant tenantB = saveTenant(TenantStatus.ACTIVE);
        saveMembership(user, tenantA, MembershipRole.USER, MembershipStatus.ACTIVE);
        Cookie session = login(user);

        mockMvc.perform(get(tenantRoute(tenantB)).cookie(session))
                .andExpect(status().isNotFound());
        assertNull(TenantContextHolder.getContext());
    }

    @Test
    void platformSuperAdminCannotEstablishTenantContextEvenWithTenantMembership() throws Exception {
        User superAdmin = saveUser();
        Tenant tenant = saveTenant(TenantStatus.ACTIVE);
        saveMembership(superAdmin, tenant, MembershipRole.TENANT_ADMIN, MembershipStatus.ACTIVE);
        platformRoleAssignmentRepository.saveAndFlush(PlatformRoleAssignmentJpaEntity.fromDomain(
                new com.pfesaas.platform.identity.PlatformRoleAssignment(
                        superAdmin.id(), PlatformRole.SUPER_ADMIN, NOW)));
        Cookie session = login(superAdmin);

        mockMvc.perform(get(tenantRoute(tenant)).cookie(session))
                .andExpect(status().isNotFound());
        assertNull(TenantContextHolder.getContext());

        mockMvc.perform(get("/api/v1/platform/context-probe").cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.platformSuperAdmin").value(true));
        assertNull(TenantContextHolder.getContext());
    }

    @Test
    void tenantRoleChecksAreExactAndTenantScoped() throws Exception {
        User support = saveUser();
        Tenant tenantA = saveTenant(TenantStatus.ACTIVE);
        Tenant tenantB = saveTenant(TenantStatus.ACTIVE);
        saveMembership(support, tenantA, MembershipRole.AGENT_SUPPORT, MembershipStatus.ACTIVE);
        saveMembership(support, tenantB, MembershipRole.USER, MembershipStatus.ACTIVE);
        Cookie session = login(support);

        mockMvc.perform(get(tenantRoute(tenantA)).cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tenantAdmin").value(false))
                .andExpect(jsonPath("$.agentSupport").value(true))
                .andExpect(jsonPath("$.tenantUser").value(false));
        assertNull(TenantContextHolder.getContext());
        mockMvc.perform(get(tenantRoute(tenantA) + "/agent-required").cookie(session))
                .andExpect(status().isOk());
        assertNull(TenantContextHolder.getContext());
        mockMvc.perform(get(tenantRoute(tenantA) + "/admin-required").cookie(session))
                .andExpect(status().isForbidden());
        assertNull(TenantContextHolder.getContext());

        mockMvc.perform(get(tenantRoute(tenantB)).cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tenantAdmin").value(false))
                .andExpect(jsonPath("$.agentSupport").value(false))
                .andExpect(jsonPath("$.tenantUser").value(true));
        assertNull(TenantContextHolder.getContext());
        mockMvc.perform(get(tenantRoute(tenantB) + "/user-required").cookie(session))
                .andExpect(status().isOk());
        assertNull(TenantContextHolder.getContext());
        mockMvc.perform(get(tenantRoute(tenantB) + "/agent-required").cookie(session))
                .andExpect(status().isForbidden());
        assertNull(TenantContextHolder.getContext());
    }

    @Test
    void tenantAdminAuthorizationAppliesOnlyToTheAdminMembershipTenant() throws Exception {
        User administrator = saveUser();
        Tenant adminTenant = saveTenant(TenantStatus.ACTIVE);
        Tenant otherTenant = saveTenant(TenantStatus.ACTIVE);
        saveMembership(administrator, adminTenant, MembershipRole.TENANT_ADMIN, MembershipStatus.ACTIVE);
        saveMembership(administrator, otherTenant, MembershipRole.USER, MembershipStatus.ACTIVE);
        Cookie session = login(administrator);

        mockMvc.perform(get(tenantRoute(adminTenant) + "/admin-required").cookie(session))
                .andExpect(status().isOk());
        assertNull(TenantContextHolder.getContext());

        mockMvc.perform(get(tenantRoute(otherTenant) + "/admin-required").cookie(session))
                .andExpect(status().isForbidden());
        assertNull(TenantContextHolder.getContext());
    }

    @Test
    void suspendedTenantAllowsReadsButRejectsWrites() throws Exception {
        User user = saveUser();
        Tenant tenant = saveTenant(TenantStatus.SUSPENDED);
        saveMembership(user, tenant, MembershipRole.TENANT_ADMIN, MembershipStatus.ACTIVE);
        Cookie session = login(user);

        mockMvc.perform(get(tenantRoute(tenant)).cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tenantStatus").value("SUSPENDED"));
        assertNull(TenantContextHolder.getContext());

        mockMvc.perform(withCsrf(post(tenantRoute(tenant))
                        .cookie(session)))
                .andExpect(status().isForbidden());
        assertNull(TenantContextHolder.getContext());
    }

    @Test
    void mismatchedTenantSelectorsAreRejectedWithoutLeakingContext() throws Exception {
        User user = saveUser();
        Tenant tenantA = saveTenant(TenantStatus.ACTIVE);
        Tenant tenantB = saveTenant(TenantStatus.ACTIVE);
        saveMembership(user, tenantA, MembershipRole.USER, MembershipStatus.ACTIVE);
        Cookie session = login(user);

        mockMvc.perform(get(tenantRoute(tenantA))
                        .cookie(session)
                        .header(TenantContextFilter.TENANT_ID_HEADER, tenantB.id()))
                .andExpect(status().isNotFound());
        assertNull(TenantContextHolder.getContext());
    }

    private User saveUser() {
        String email = UUID.randomUUID() + "@example.test";
        User user = new User(
                UUID.randomUUID(),
                email,
                "Tenant Context User",
                new PasswordHash(passwordEncoder.encode(PASSWORD)),
                UserStatus.ACTIVE,
                0,
                NOW,
                NOW);
        userRepository.saveAndFlush(UserJpaEntity.fromDomain(user));
        return user;
    }

    private Tenant saveTenant(TenantStatus status) {
        Tenant tenant = new Tenant(UUID.randomUUID(), "Tenant " + UUID.randomUUID(), status, NOW, NOW);
        tenantRepository.saveAndFlush(TenantJpaEntity.fromDomain(tenant));
        return tenant;
    }

    private void saveMembership(User user, Tenant tenant, MembershipRole role, MembershipStatus status) {
        membershipRepository.saveAndFlush(MembershipJpaEntity.fromDomain(new Membership(
                UUID.randomUUID(), user.id(), tenant.id(), role, status, NOW, NOW)));
    }

    private Cookie login(User user) throws Exception {
        MvcResult result = mockMvc.perform(withCsrf(post("/api/v1/auth/login"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(new LoginRequest(user.email(), PASSWORD))))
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

    private String tenantRoute(Tenant tenant) {
        return "/api/v1/tenants/" + tenant.id() + "/context-probe";
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class ProbeConfiguration {

        @Bean
        TenantProbeController tenantProbeController(TenantAuthorizationService authorizationService) {
            return new TenantProbeController(authorizationService);
        }
    }

    @RestController
    static class TenantProbeController {

        private final TenantAuthorizationService authorizationService;

        TenantProbeController(TenantAuthorizationService authorizationService) {
            this.authorizationService = authorizationService;
        }

        @GetMapping({"/api/v1/tenants/{tenantId}/context-probe", "/api/v1/context-probe"})
        Map<String, Object> context() {
            TenantContext context = TenantContextHolder.requireContext();
            return Map.of(
                    "tenantId", context.tenantId().toString(),
                    "role", context.membershipRole().name(),
                    "tenantStatus", context.tenantStatus().name(),
                    "tenantAdmin", authorizationService.hasActiveTenantAdmin(),
                    "agentSupport", authorizationService.hasActiveAgentSupport(),
                    "tenantUser", authorizationService.hasActiveTenantUser(),
                    "platformSuperAdmin", authorizationService.hasPlatformSuperAdmin());
        }

        @GetMapping("/api/v1/platform/context-probe")
        Map<String, Boolean> platformContext() {
            return Map.of("platformSuperAdmin", authorizationService.hasPlatformSuperAdmin());
        }

        @GetMapping("/api/v1/tenants/{tenantId}/context-probe/admin-required")
        String tenantAdminRequired() {
            authorizationService.requireActiveTenantAdmin();
            return "allowed";
        }

        @GetMapping("/api/v1/tenants/{tenantId}/context-probe/agent-required")
        String agentSupportRequired() {
            authorizationService.requireActiveAgentSupport();
            return "allowed";
        }

        @GetMapping("/api/v1/tenants/{tenantId}/context-probe/user-required")
        String tenantUserRequired() {
            authorizationService.requireActiveTenantUser();
            return "allowed";
        }

        @PostMapping("/api/v1/tenants/{tenantId}/context-probe")
        String write() {
            authorizationService.requireTenantWritable();
            return "written";
        }
    }
}
