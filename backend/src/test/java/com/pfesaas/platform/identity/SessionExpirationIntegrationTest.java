package com.pfesaas.platform.identity;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pfesaas.platform.identity.auth.api.LoginRequest;
import com.pfesaas.platform.identity.persistence.UserJpaEntity;
import com.pfesaas.platform.identity.persistence.UserRepository;
import jakarta.servlet.http.Cookie;
import java.time.Instant;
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
@SpringBootTest(properties = "app.session.max-age=1ms")
@AutoConfigureMockMvc
@Transactional
class SessionExpirationIntegrationTest {

    private static final String PASSWORD = "very-secure-password-2026";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void authenticatedSessionIsRejectedAfterAbsoluteMaximumAge() throws Exception {
        String email = UUID.randomUUID() + "@example.test";
        Instant now = Instant.now();
        User user = new User(
                UUID.randomUUID(),
                email,
                "Session Expiration User",
                new PasswordHash(passwordEncoder.encode(PASSWORD)),
                UserStatus.ACTIVE,
                0,
                now,
                now);
        userRepository.saveAndFlush(UserJpaEntity.fromDomain(user));

        MvcResult result = mockMvc.perform(withCsrf(post("/api/v1/auth/login"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(new LoginRequest(email, PASSWORD))))
                .andExpect(status().isOk())
                .andReturn();
        Cookie sessionCookie = result.getResponse().getCookie("SESSION");
        assertNotNull(sessionCookie);

        Thread.sleep(25L);

        mockMvc.perform(get("/api/v1/protected-resource").cookie(sessionCookie))
                .andExpect(status().isUnauthorized());
    }

    private MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder request) throws Exception {
        MvcResult csrfResult = mockMvc.perform(get("/api/v1/auth/csrf"))
                .andExpect(status().isNoContent())
                .andReturn();
        Cookie tokenCookie = csrfResult.getResponse().getCookie("XSRF-TOKEN");
        return request.cookie(tokenCookie).header("X-XSRF-TOKEN", tokenCookie.getValue());
    }
}
