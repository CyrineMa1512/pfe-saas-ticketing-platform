package com.pfesaas.platform.tenant.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.core.type.TypeReference;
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
class TenantManagementIntegrationTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");
    private static final String PASSWORD = "very-secure-password-2026";
    private static final String TENANTS_URL = "/api/v1/platform/tenants";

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
    void superAdminCreatesActiveTenantWithoutCreatingMembership() throws Exception {
        User superAdmin = saveUser();
        grantSuperAdmin(superAdmin);
        Cookie session = login(superAdmin);

        MvcResult result = mockMvc.perform(withCsrf(post(TENANTS_URL)
                        .cookie(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"  Customer Acme  "}
                                """)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.name").value("Customer Acme"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andExpect(jsonPath("$.updatedAt").isNotEmpty())
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.memberships").doesNotExist())
                .andReturn();

        TenantResponse created = objectMapper.readValue(result.getResponse().getContentAsByteArray(), TenantResponse.class);
        assertNotNull(created.id());
        assertTrue(membershipRepository.findByUserIdAndTenantId(superAdmin.id(), created.id()).isEmpty());
    }

    @Test
    void superAdminListsTenantResponsesWithoutInternalFields() throws Exception {
        User superAdmin = saveUser();
        grantSuperAdmin(superAdmin);
        Cookie session = login(superAdmin);
        Tenant expected = saveTenant("Listed tenant", TenantStatus.ACTIVE);

        MvcResult result = mockMvc.perform(get(TENANTS_URL).cookie(session))
                .andExpect(status().isOk())
                .andReturn();

        List<TenantResponse> tenants = objectMapper.readValue(
                result.getResponse().getContentAsByteArray(), new TypeReference<>() {});
        assertTrue(tenants.contains(TenantResponse.from(expected)));
        assertFalse(result.getResponse().getContentAsString().contains("passwordHash"));
        assertFalse(result.getResponse().getContentAsString().contains("memberships"));
    }

    @Test
    void superAdminCanSuspendAndReactivateTenant() throws Exception {
        User superAdmin = saveUser();
        grantSuperAdmin(superAdmin);
        Cookie session = login(superAdmin);
        Tenant tenant = saveTenant("Lifecycle tenant", TenantStatus.ACTIVE);

        mockMvc.perform(withCsrf(patch(TENANTS_URL + "/" + tenant.id() + "/suspend").cookie(session)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(tenant.id().toString()))
                .andExpect(jsonPath("$.status").value("SUSPENDED"));
        assertEquals(TenantStatus.SUSPENDED, tenantRepository.findById(tenant.id()).orElseThrow().toDomain().status());

        mockMvc.perform(withCsrf(patch(TENANTS_URL + "/" + tenant.id() + "/reactivate").cookie(session)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(tenant.id().toString()))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
        assertEquals(TenantStatus.ACTIVE, tenantRepository.findById(tenant.id()).orElseThrow().toDomain().status());
    }

    @Test
    void allTenantManagementEndpointsRequireAuthentication() throws Exception {
        mockMvc.perform(get(TENANTS_URL)).andExpect(status().isUnauthorized());
        mockMvc.perform(post(TENANTS_URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Unauthorized tenant\"}"))
                .andExpect(status().isUnauthorized());
        UUID tenantId = UUID.randomUUID();
        mockMvc.perform(patch(TENANTS_URL + "/" + tenantId + "/suspend"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(patch(TENANTS_URL + "/" + tenantId + "/reactivate"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void tenantAdminAgentAndUserCannotUsePlatformTenantManagement() throws Exception {
        Tenant tenant = saveTenant("Member tenant", TenantStatus.ACTIVE);
        for (MembershipRole role : MembershipRole.values()) {
            User user = saveUser();
            saveMembership(user, tenant, role);
            Cookie session = login(user);

            mockMvc.perform(get(TENANTS_URL).cookie(session)).andExpect(status().isForbidden());
            mockMvc.perform(withCsrf(post(TENANTS_URL)
                            .cookie(session)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"name\":\"Forbidden tenant\"}")))
                    .andExpect(status().isForbidden());
            mockMvc.perform(withCsrf(patch(TENANTS_URL + "/" + tenant.id() + "/suspend").cookie(session)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(patch(TENANTS_URL + "/" + tenant.id() + "/suspend").cookie(session))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void tenantNameValidationRejectsBlankAndOverlongNames() throws Exception {
        User superAdmin = saveUser();
        grantSuperAdmin(superAdmin);
        Cookie session = login(superAdmin);

        for (String requestBody : List.of(
                "{\"name\":\"\"}",
                "{\"name\":\"   \"}",
                "{\"name\":\"" + "a".repeat(161) + "\"}",
                "{}")) {
            mockMvc.perform(withCsrf(post(TENANTS_URL)
                            .cookie(session)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(requestBody)))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    void statusChangesForNonexistentTenantReturnNotFound() throws Exception {
        User superAdmin = saveUser();
        grantSuperAdmin(superAdmin);
        Cookie session = login(superAdmin);
        UUID missingTenantId = UUID.randomUUID();

        mockMvc.perform(withCsrf(patch(TENANTS_URL + "/" + missingTenantId + "/suspend").cookie(session)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Tenant not found"));
        mockMvc.perform(withCsrf(patch(TENANTS_URL + "/" + missingTenantId + "/reactivate").cookie(session)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Tenant not found"));
    }

    @Test
    void corsAllowsPatchOnlyForConfiguredFrontendOrigin() throws Exception {
        mockMvc.perform(options(TENANTS_URL)
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "PATCH"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"))
                .andExpect(header().string("Access-Control-Allow-Methods", org.hamcrest.Matchers.containsString("PATCH")));

        mockMvc.perform(options(TENANTS_URL)
                        .header("Origin", "https://untrusted.example")
                        .header("Access-Control-Request-Method", "PATCH"))
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }

    private User saveUser() {
        User user = new User(
                UUID.randomUUID(),
                UUID.randomUUID() + "@example.test",
                "Tenant Management User",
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

    private void saveMembership(User user, Tenant tenant, MembershipRole role) {
        membershipRepository.saveAndFlush(MembershipJpaEntity.fromDomain(new Membership(
                UUID.randomUUID(), user.id(), tenant.id(), role, MembershipStatus.ACTIVE, NOW, NOW)));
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
}
