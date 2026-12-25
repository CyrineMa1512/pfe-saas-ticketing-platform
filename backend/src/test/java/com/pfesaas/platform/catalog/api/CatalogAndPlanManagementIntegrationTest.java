package com.pfesaas.platform.catalog.api;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pfesaas.platform.catalog.CatalogServiceItem;
import com.pfesaas.platform.catalog.CatalogServiceStatus;
import com.pfesaas.platform.catalog.persistence.CatalogServiceJpaEntity;
import com.pfesaas.platform.catalog.persistence.CatalogServiceRepository;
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
import com.pfesaas.platform.subscription.BillingInterval;
import jakarta.servlet.http.Cookie;
import java.math.BigDecimal;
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
class CatalogAndPlanManagementIntegrationTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");
    private static final String PASSWORD = "very-secure-password-2026";
    private static final String SERVICES_URL = "/api/v1/platform/catalog/services";
    private static final String PLANS_URL = "/api/v1/platform/subscription-plans";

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
    private CatalogServiceRepository catalogServiceRepository;

    @Test
    void superAdminCanCreateListUpdateAndDeactivateCatalogServices() throws Exception {
        User superAdmin = saveUser();
        grantSuperAdmin(superAdmin);
        Cookie session = login(superAdmin);

        MvcResult createdResult = mockMvc.perform(withCsrf(post(SERVICES_URL)
                        .cookie(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Priority Support","description":"Priority technical support"}
                                """)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andExpect(jsonPath("$.updatedAt").isNotEmpty())
                .andReturn();
        UUID serviceId = UUID.fromString(objectMapper.readTree(createdResult.getResponse().getContentAsByteArray())
                .get("id")
                .asText());

        mockMvc.perform(get(SERVICES_URL).cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(serviceId.toString()))
                .andExpect(jsonPath("$[0].name").value("Priority Support"));

        mockMvc.perform(withCsrf(put(SERVICES_URL + "/" + serviceId)
                        .cookie(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Premium Support","description":"Updated support details"}
                                """)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Premium Support"))
                .andExpect(jsonPath("$.description").value("Updated support details"));

        mockMvc.perform(withCsrf(patch(SERVICES_URL + "/" + serviceId + "/deactivate").cookie(session)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INACTIVE"));
        mockMvc.perform(withCsrf(patch(SERVICES_URL + "/" + serviceId + "/activate").cookie(session)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    @Test
    void superAdminCanCreateListGetUpdateAndDeactivatePlansWithServices() throws Exception {
        User superAdmin = saveUser();
        grantSuperAdmin(superAdmin);
        Cookie session = login(superAdmin);
        CatalogServiceItem service = saveCatalogService("Support", CatalogServiceStatus.ACTIVE);

        MvcResult createdResult = mockMvc.perform(withCsrf(post(PLANS_URL)
                        .cookie(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(planRequest("Starter", "19.99", 10, 5, List.of(service.id())))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.currency").value("EUR"))
                .andExpect(jsonPath("$.billingInterval").value("MONTHLY"))
                .andExpect(jsonPath("$.serviceIds[0]").value(service.id().toString()))
                .andReturn();
        UUID planId = UUID.fromString(objectMapper.readTree(createdResult.getResponse().getContentAsByteArray())
                .get("id")
                .asText());

        mockMvc.perform(get(PLANS_URL).cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(planId.toString()))
                .andExpect(jsonPath("$[0].serviceIds[0]").value(service.id().toString()));
        mockMvc.perform(get(PLANS_URL + "/" + planId).cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.price").value(19.99));

        mockMvc.perform(withCsrf(put(PLANS_URL + "/" + planId)
                        .cookie(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(planRequest("Business", "49.50", 500, 25, List.of(service.id())))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Business"))
                .andExpect(jsonPath("$.billingInterval").value("MONTHLY"))
                .andExpect(jsonPath("$.maxOpenTickets").value(500))
                .andExpect(jsonPath("$.maxActiveMembers").value(25))
                .andExpect(jsonPath("$.serviceIds[0]").value(service.id().toString()));

        mockMvc.perform(withCsrf(patch(PLANS_URL + "/" + planId + "/deactivate").cookie(session)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INACTIVE"));
        mockMvc.perform(withCsrf(patch(PLANS_URL + "/" + planId + "/activate").cookie(session)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    @Test
    void planRejectsInvalidPricesAndNegativeQuotas() throws Exception {
        User superAdmin = saveUser();
        grantSuperAdmin(superAdmin);
        Cookie session = login(superAdmin);

        for (String request : List.of(
                planRequest("Bad price", "-1.00", 10, 5, List.of()),
                planRequest("Excess precision", "19.999", 10, 5, List.of()),
                planRequest("Negative tickets", "19.99", -1, 5, List.of()),
                planRequest("Negative members", "19.99", 10, -1, List.of()),
                planRequest("Missing ticket quota", "19.99", 10, 5, List.of())
                        .replace("  \"maxOpenTickets\": 10,\n", ""))) {
            mockMvc.perform(withCsrf(post(PLANS_URL)
                            .cookie(session)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(request)))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    void planCannotReferenceInactiveCatalogServices() throws Exception {
        User superAdmin = saveUser();
        grantSuperAdmin(superAdmin);
        Cookie session = login(superAdmin);
        CatalogServiceItem service = saveCatalogService("Inactive support", CatalogServiceStatus.INACTIVE);

        mockMvc.perform(withCsrf(post(PLANS_URL)
                        .cookie(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(planRequest("Starter", "19.99", 10, 5, List.of(service.id())))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unauthenticatedAndNonSuperAdminRequestsAreRejectedAndCsrfRemainsRequired() throws Exception {
        UUID missingId = UUID.randomUUID();
        mockMvc.perform(get(SERVICES_URL)).andExpect(status().isUnauthorized());
        mockMvc.perform(post(SERVICES_URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"No session","description":"No session"}
                                """))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get(PLANS_URL)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(PLANS_URL + "/" + missingId)).andExpect(status().isUnauthorized());
        mockMvc.perform(post(PLANS_URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(planRequest("No session", "19.99", 10, 5, List.of())))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(patch(PLANS_URL + "/" + missingId + "/deactivate")).andExpect(status().isUnauthorized());

        User tenantAdmin = saveUser();
        Cookie tenantAdminSession = login(tenantAdmin);
        mockMvc.perform(get(SERVICES_URL).cookie(tenantAdminSession)).andExpect(status().isForbidden());
        mockMvc.perform(get(PLANS_URL).cookie(tenantAdminSession)).andExpect(status().isForbidden());
        mockMvc.perform(withCsrf(post(SERVICES_URL)
                        .cookie(tenantAdminSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Forbidden","description":"Forbidden"}
                                """)))
                .andExpect(status().isForbidden());
        mockMvc.perform(withCsrf(post(PLANS_URL)
                        .cookie(tenantAdminSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(planRequest("Forbidden", "19.99", 10, 5, List.of()))))
                .andExpect(status().isForbidden());

        User superAdmin = saveUser();
        grantSuperAdmin(superAdmin);
        Cookie superAdminSession = login(superAdmin);
        mockMvc.perform(post(SERVICES_URL)
                        .cookie(superAdminSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Missing CSRF","description":"Missing CSRF"}
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    void platformCatalogCorsAllowsPutForTheConfiguredFrontendOnly() throws Exception {
        mockMvc.perform(options(SERVICES_URL)
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "PUT"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"))
                .andExpect(header().string("Access-Control-Allow-Methods", org.hamcrest.Matchers.containsString("PUT")));

        mockMvc.perform(options(SERVICES_URL)
                        .header("Origin", "https://untrusted.example")
                        .header("Access-Control-Request-Method", "PUT"))
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }

    private User saveUser() {
        User user = new User(
                UUID.randomUUID(),
                UUID.randomUUID() + "@example.test",
                "Catalog Management User",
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

    private CatalogServiceItem saveCatalogService(String name, CatalogServiceStatus status) {
        CatalogServiceItem item =
                new CatalogServiceItem(UUID.randomUUID(), name, "Description for " + name, status, NOW, NOW);
        return catalogServiceRepository
                .saveAndFlush(CatalogServiceJpaEntity.fromDomain(item))
                .toDomain();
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
        assertNotNull(tokenCookie, "CSRF endpoint did not return a token cookie");
        return request.cookie(tokenCookie).header("X-XSRF-TOKEN", tokenCookie.getValue());
    }

    private String planRequest(
            String name, String price, int maxOpenTickets, int maxActiveMembers, List<UUID> serviceIds) {
        String servicesJson;
        try {
            servicesJson = objectMapper.writeValueAsString(serviceIds);
        } catch (com.fasterxml.jackson.core.JsonProcessingException exception) {
            throw new IllegalStateException("Could not serialize test service IDs", exception);
        }
        return """
                {
                  "name": "%s",
                  "description": "A test subscription plan",
                  "price": %s,
                  "currency": "EUR",
                  "billingInterval": "MONTHLY",
                  "maxOpenTickets": %d,
                  "maxActiveMembers": %d,
                  "serviceIds": %s
                }
                """
                .formatted(name, price, maxOpenTickets, maxActiveMembers, servicesJson);
    }
}
