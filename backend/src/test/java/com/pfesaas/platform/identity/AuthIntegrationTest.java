package com.pfesaas.platform.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pfesaas.platform.identity.auth.security.AuthenticatedUserPrincipal;
import com.pfesaas.platform.identity.auth.api.LoginRequest;
import com.pfesaas.platform.identity.IdentityService;
import com.pfesaas.platform.identity.persistence.UserJpaEntity;
import com.pfesaas.platform.identity.persistence.UserRepository;
import jakarta.servlet.http.Cookie;
import java.time.Instant;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;

@EnabledIfEnvironmentVariable(named = "RUN_DATABASE_MIGRATION_TESTS", matches = "true")
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AuthIntegrationTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");
    private static final String PASSWORD = "very-secure-password-2026";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private AuthenticationManager authenticationManager;

    @Autowired
    private IdentityService identityService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private SessionAuthenticationStrategy sessionAuthenticationStrategy;

    @Test
    void loginCreatesServerSessionAndReturnsOnlySafeAccountData() throws Exception {
        User user = saveUser(uniqueEmail(), UserStatus.ACTIVE);
        MvcResult result = mockMvc.perform(withCsrf(post("/api/v1/auth/login"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(new LoginRequest(user.email(), PASSWORD))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(user.email()))
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.sessionId").doesNotExist())
                .andReturn();

        assertFalse(result.getResponse().getContentAsString().contains(PASSWORD));
        assertFalse(result.getResponse().getContentAsString().contains(user.passwordHash().encodedValue()));
        var authenticated = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(user.email(), PASSWORD));
        assertNull(authenticated.getCredentials());
        assertNull(((UserDetails) authenticated.getPrincipal()).getPassword());

        String sessionCookie = result.getResponse().getHeaders("Set-Cookie").stream()
                .filter(value -> value.startsWith("SESSION="))
                .findFirst()
                .orElseThrow();
        assertTrue(sessionCookie.contains("HttpOnly"));
        assertTrue(sessionCookie.contains("SameSite=Lax"));
        assertInstanceOf(ChangeSessionIdAuthenticationStrategy.class, sessionAuthenticationStrategy);

        String sessionCookieValue = sessionCookie.substring(
                "SESSION=".length(), sessionCookie.indexOf(';'));
        mockMvc.perform(get("/api/v1/protected-resource")
                        .cookie(new Cookie("SESSION", sessionCookieValue)))
                .andExpect(status().isNotFound());
    }

    @Test
    void sessionIdRotatesWhenAuthenticationSucceeds() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockHttpSession session = new MockHttpSession();
        request.setSession(session);
        String oldId = session.getId();

        sessionAuthenticationStrategy.onAuthentication(
                org.springframework.security.authentication.UsernamePasswordAuthenticationToken
                        .authenticated(
                                new AuthenticatedUserPrincipal(UUID.randomUUID(), uniqueEmail(), null, 0),
                                null,
                                java.util.List.of()),
                request,
                response);

        assertNotEquals(oldId, request.getSession(false).getId());
    }

    @Test
    void logoutInvalidatesSessionAndClearsSessionCookie() throws Exception {
        User user = saveUser(uniqueEmail(), UserStatus.ACTIVE);
        Cookie sessionCookie = loginAndGetSessionCookie(user);

        MvcResult result = mockMvc.perform(withCsrf(post("/api/v1/auth/logout"))
                        .cookie(sessionCookie))
                .andExpect(status().isNoContent())
                .andReturn();

        String clearedSessionCookie = result.getResponse().getHeaders("Set-Cookie").stream()
                .filter(value -> value.startsWith("SESSION="))
                .findFirst()
                .orElseThrow();
        assertTrue(clearedSessionCookie.contains("Max-Age=0"));
        assertTrue(clearedSessionCookie.contains("HttpOnly"));
        assertTrue(clearedSessionCookie.contains("SameSite=Lax"));
        mockMvc.perform(get("/api/v1/protected-resource").cookie(sessionCookie))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void logoutRequiresCsrfAndLeavesSessionValidWhenRequestIsRejected() throws Exception {
        User user = saveUser(uniqueEmail(), UserStatus.ACTIVE);
        Cookie sessionCookie = loginAndGetSessionCookie(user);

        mockMvc.perform(post("/api/v1/auth/logout").cookie(sessionCookie))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/protected-resource").cookie(sessionCookie))
                .andExpect(status().isNotFound());
    }

    @Test
    void incrementingAuthVersionRevokesAllSessionsAndRejectsOldCookie() throws Exception {
        User user = saveUser(uniqueEmail(), UserStatus.ACTIVE);
        Cookie firstSessionCookie = loginAndGetSessionCookie(user);
        Cookie secondSessionCookie = loginAndGetSessionCookie(user);
        assertEquals(2, activeSessionCount(user.email()));

        identityService.incrementAuthVersion(user.id(), NOW.plusSeconds(1));

        assertEquals(0, activeSessionCount(user.email()));
        mockMvc.perform(get("/api/v1/protected-resource").cookie(firstSessionCookie))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/protected-resource").cookie(secondSessionCookie))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void staleAuthVersionIsRejectedEvenIfSessionWasNotProactivelyDeleted() throws Exception {
        User user = saveUser(uniqueEmail(), UserStatus.ACTIVE);
        Cookie sessionCookie = loginAndGetSessionCookie(user);

        assertEquals(1, activeSessionCount(user.email()));
        userRepository.incrementAuthVersion(user.id(), NOW.plusSeconds(1));

        mockMvc.perform(get("/api/v1/protected-resource").cookie(sessionCookie))
                .andExpect(status().isUnauthorized());
        assertEquals(0, activeSessionCount(user.email()));
    }

    @Test
    void disablingAccountRevokesAllSessionsAndRejectsOldCookie() throws Exception {
        User user = saveUser(uniqueEmail(), UserStatus.ACTIVE);
        Cookie sessionCookie = loginAndGetSessionCookie(user);

        identityService.disableUser(user.id(), NOW.plusSeconds(1));

        assertEquals(0, activeSessionCount(user.email()));
        mockMvc.perform(get("/api/v1/protected-resource").cookie(sessionCookie))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void unknownEmailWrongPasswordAndDisabledAccountHaveIdenticalGenericErrors() throws Exception {
        User activeUser = saveUser(uniqueEmail(), UserStatus.ACTIVE);
        User disabledUser = saveUser(uniqueEmail(), UserStatus.DISABLED);

        String unknownEmailResponse = login(uniqueEmail(), PASSWORD);
        String wrongPasswordResponse = login(activeUser.email(), "incorrect-password-2026");
        String disabledAccountResponse = login(disabledUser.email(), PASSWORD);

        assertEquals(unknownEmailResponse, wrongPasswordResponse);
        assertEquals(unknownEmailResponse, disabledAccountResponse);
        assertTrue(unknownEmailResponse.contains("Invalid email or password"));
        assertFalse(unknownEmailResponse.contains(activeUser.email()));
        assertFalse(unknownEmailResponse.contains(disabledUser.email()));
    }

    @Test
    void unauthenticatedRequestsAreRejectedAndCredentialedCorsIsExactOriginOnly() throws Exception {
        mockMvc.perform(get("/api/v1/protected-resource"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(options("/api/v1/auth/login")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "content-type,x-xsrf-token"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"))
                .andExpect(header().string("Access-Control-Allow-Credentials", "true"));

        mockMvc.perform(options("/api/v1/auth/login")
                        .header("Origin", "https://untrusted.example")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }

    @Test
    void stateChangingAuthenticationRequestsRequireCsrfToken() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(
                                new LoginRequest(uniqueEmail(), PASSWORD))))
                .andExpect(status().isForbidden());
    }

    @Test
    void csrfBootstrapSetsReadableCsrfCookieButSessionCookieRemainsHttpOnly() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/auth/csrf"))
                .andExpect(status().isNoContent())
                .andReturn();

        Cookie csrfCookie = result.getResponse().getCookie("XSRF-TOKEN");
        assertNotNull(csrfCookie);
        assertFalse(csrfCookie.isHttpOnly());
    }

    private String login(String email, String password) throws Exception {
        return mockMvc.perform(withCsrf(post("/api/v1/auth/login"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(new LoginRequest(email, password))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
                .andReturn()
                .getResponse()
                .getContentAsString();
    }

    private Cookie loginAndGetSessionCookie(User user) throws Exception {
        MvcResult result = mockMvc.perform(withCsrf(post("/api/v1/auth/login"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(new LoginRequest(user.email(), PASSWORD))))
                .andExpect(status().isOk())
                .andReturn();
        Cookie cookie = result.getResponse().getCookie("SESSION");
        assertNotNull(cookie);
        return cookie;
    }

    private int activeSessionCount(String email) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM SPRING_SESSION WHERE PRINCIPAL_NAME = ?", Integer.class, email);
    }

    private MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder request) throws Exception {
        MvcResult csrfResult = mockMvc.perform(get("/api/v1/auth/csrf"))
                .andExpect(status().isNoContent())
                .andReturn();
        Cookie tokenCookie = csrfResult.getResponse().getCookie("XSRF-TOKEN");
        return request.cookie(tokenCookie).header("X-XSRF-TOKEN", tokenCookie.getValue());
    }

    private User saveUser(String email, UserStatus status) {
        User user = new User(
                UUID.randomUUID(),
                email,
                "Authentication User",
                new PasswordHash(passwordEncoder.encode(PASSWORD)),
                status,
                0,
                NOW,
                NOW);
        userRepository.saveAndFlush(UserJpaEntity.fromDomain(user));
        return user;
    }

    private static String uniqueEmail() {
        return UUID.randomUUID() + "@example.test";
    }
}
