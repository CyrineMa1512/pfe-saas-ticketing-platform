package com.pfesaas.platform.identity.auth.security;

import com.pfesaas.platform.identity.IdentityService;
import com.pfesaas.platform.identity.UserProfile;
import com.pfesaas.platform.identity.UserStatus;
import com.pfesaas.platform.shared.exception.EntityNotFoundException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

public final class AuthenticatedSessionFilter extends OncePerRequestFilter {

    public static final String AUTHENTICATED_AT_ATTRIBUTE =
            AuthenticatedSessionFilter.class.getName() + ".authenticatedAt";

    private final IdentityService identityService;
    private final Duration maximumSessionAge;
    private final boolean secureCookie;

    public AuthenticatedSessionFilter(
            IdentityService identityService, Duration maximumSessionAge, boolean secureCookie) {
        this.identityService = identityService;
        this.maximumSessionAge = maximumSessionAge;
        this.secureCookie = secureCookie;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            filterChain.doFilter(request, response);
            return;
        }

        HttpSession session = request.getSession(false);
        if (session == null || !hasCurrentSessionState(session, authentication)) {
            invalidateSession(session, response);
            return;
        }

        AuthenticatedUserPrincipal principal = (AuthenticatedUserPrincipal) authentication.getPrincipal();
        UserProfile currentUser;
        try {
            currentUser = identityService.getUser(principal.userId());
        } catch (EntityNotFoundException exception) {
            invalidateSession(session, response);
            return;
        }

        if (currentUser.status() != UserStatus.ACTIVE
                || currentUser.authVersion() != principal.authVersion()) {
            invalidateSession(session, response);
            return;
        }

        filterChain.doFilter(request, response);
    }

    private boolean hasCurrentSessionState(HttpSession session, Authentication authentication) {
        if (!(authentication.getPrincipal() instanceof AuthenticatedUserPrincipal)) {
            return false;
        }

        Object authenticatedAt = session.getAttribute(AUTHENTICATED_AT_ATTRIBUTE);
        if (!(authenticatedAt instanceof Long timestamp)) {
            return false;
        }

        return Instant.now().isBefore(Instant.ofEpochMilli(timestamp).plus(maximumSessionAge));
    }

    private void invalidateSession(HttpSession session, HttpServletResponse response) {
        if (session != null) {
            session.invalidate();
        }
        SecurityContextHolder.clearContext();
        SessionCookieSupport.clearSessionCookie(response, secureCookie);
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
    }
}
