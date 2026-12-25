package com.pfesaas.platform.identity;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pfesaas.platform.identity.auth.api.RegistrationRequest;
import com.pfesaas.platform.identity.persistence.PlatformRoleAssignmentRepository;
import com.pfesaas.platform.identity.persistence.UserJpaEntity;
import com.pfesaas.platform.identity.persistence.UserRepository;
import com.pfesaas.platform.membership.persistence.MembershipRepository;
import jakarta.servlet.http.Cookie;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

@EnabledIfEnvironmentVariable(named = "RUN_DATABASE_MIGRATION_TESTS", matches = "true")
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class RegistrationIntegrationTest {

    private static final String PASSWORD = "very-secure-password-2026";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private MembershipRepository membershipRepository;

    @Autowired
    private PlatformRoleAssignmentRepository platformRoleAssignmentRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void registersGlobalAccountWithNormalizedEmailAndBcryptHashOnly() throws Exception {
        String email = uniqueEmail();
        RegistrationRequest request = new RegistrationRequest("  " + email.toUpperCase() + " ", "  Test User  ", PASSWORD);

        String response = mockMvc.perform(withCsrf(post("/api/v1/auth/register"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.displayName").value("Test User"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.password_hash").doesNotExist())
                .andReturn()
                .getResponse()
                .getContentAsString();

        UserJpaEntity user = userRepository.findByEmail(email).orElseThrow();
        String passwordHash = user.toDomain().passwordHash().encodedValue();
        assertTrue(passwordHash.startsWith("$2"));
        assertTrue(passwordEncoder.matches(PASSWORD, passwordHash));
        assertFalse(passwordHash.equals(PASSWORD));
        assertFalse(response.contains(PASSWORD));
        assertTrue(membershipRepository.findAllByUserIdOrderByCreatedAtAsc(user.toDomain().id()).isEmpty());
        assertFalse(platformRoleAssignmentRepository.existsByUserIdAndRole(
                user.toDomain().id(), PlatformRole.SUPER_ADMIN));
    }

    @Test
    void duplicateEmailReturnsConflictAfterNormalization() throws Exception {
        String email = uniqueEmail();
        RegistrationRequest first = new RegistrationRequest(email, "First User", PASSWORD);
        RegistrationRequest duplicate = new RegistrationRequest(email.toUpperCase(), "Second User", PASSWORD);

        mockMvc.perform(withCsrf(post("/api/v1/auth/register"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(first)))
                .andExpect(status().isCreated());

        mockMvc.perform(withCsrf(post("/api/v1/auth/register"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(duplicate)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_ALREADY_REGISTERED"));
    }

    @Test
    void registrationIgnoresClientSuppliedPrivilegedRoleFields() throws Exception {
        String email = uniqueEmail();
        String request = """
                {
                  "email": "%s",
                  "displayName": "Test User",
                  "password": "%s",
                  "role": "TENANT_ADMIN",
                  "platformRole": "SUPER_ADMIN"
                }
                """.formatted(email, PASSWORD);

        mockMvc.perform(withCsrf(post("/api/v1/auth/register"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isCreated());

        UUID userId = userRepository.findByEmail(email).orElseThrow().toDomain().id();
        assertTrue(membershipRepository.findAllByUserIdOrderByCreatedAtAsc(userId).isEmpty());
        assertFalse(platformRoleAssignmentRepository.existsByUserIdAndRole(userId, PlatformRole.SUPER_ADMIN));
    }

    @Test
    void invalidRegistrationInputsAreRejected() throws Exception {
        RegistrationRequest request = new RegistrationRequest("not-an-email", " ", "short");

        mockMvc.perform(withCsrf(post("/api/v1/auth/register"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(request)))
                .andExpect(status().isBadRequest());
    }

    private MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder request) throws Exception {
        MvcResult csrfResult = mockMvc.perform(get("/api/v1/auth/csrf"))
                .andExpect(status().isNoContent())
                .andReturn();
        Cookie tokenCookie = csrfResult.getResponse().getCookie("XSRF-TOKEN");
        return request.cookie(tokenCookie).header("X-XSRF-TOKEN", tokenCookie.getValue());
    }

    private static String uniqueEmail() {
        return UUID.randomUUID() + "@example.test";
    }
}
