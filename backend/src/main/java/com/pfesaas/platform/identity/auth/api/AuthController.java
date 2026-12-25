package com.pfesaas.platform.identity.auth.api;

import com.pfesaas.platform.identity.EmailNormalizer;
import com.pfesaas.platform.identity.IdentityService;
import com.pfesaas.platform.identity.PlatformRole;
import com.pfesaas.platform.identity.UserProfile;
import com.pfesaas.platform.identity.UserStatus;
import com.pfesaas.platform.identity.auth.security.AuthenticatedSessionFilter;
import com.pfesaas.platform.identity.auth.security.AuthenticatedUserPrincipal;
import com.pfesaas.platform.identity.auth.security.SessionCookieSupport;
import com.pfesaas.platform.membership.MembershipService;
import com.pfesaas.platform.membership.persistence.UserMembershipSummary;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthenticationManager authenticationManager;
    private final IdentityService identityService;
    private final MembershipService membershipService;
    private final SecurityContextRepository securityContextRepository;
    private final SessionAuthenticationStrategy sessionAuthenticationStrategy;
    private final CsrfTokenRepository csrfTokenRepository;
    private final boolean secureSessionCookie;

    public AuthController(
            AuthenticationManager authenticationManager,
            IdentityService identityService,
            MembershipService membershipService,
            SecurityContextRepository securityContextRepository,
            SessionAuthenticationStrategy sessionAuthenticationStrategy,
            CsrfTokenRepository csrfTokenRepository,
            @Value("${app.session.cookie.secure:false}") boolean secureSessionCookie) {
        this.authenticationManager = authenticationManager;
        this.identityService = identityService;
        this.membershipService = membershipService;
        this.securityContextRepository = securityContextRepository;
        this.sessionAuthenticationStrategy = sessionAuthenticationStrategy;
        this.csrfTokenRepository = csrfTokenRepository;
        this.secureSessionCookie = secureSessionCookie;
    }

    @GetMapping("/csrf")
    public ResponseEntity<Void> csrfBootstrap(CsrfToken csrfToken) {
        csrfToken.getToken();
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me")
    public CurrentUserResponse me(@AuthenticationPrincipal AuthenticatedUserPrincipal principal) {
        UUID userId = principal.userId();
        UserProfile profile = identityService.getUser(userId);
        List<String> platformRoles = identityService.findPlatformRoles(userId).stream()
                .map(PlatformRole::name)
                .toList();
        List<UserMembershipSummary> memberships = membershipService.findUserMembershipSummaries(userId);
        return new CurrentUserResponse(
                profile.id(),
                profile.email(),
                profile.displayName(),
                profile.status(),
                profile.createdAt(),
                platformRoles,
                memberships);
    }

    @PostMapping("/login")
    public AccountResponse login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {
        String normalizedEmail;
        try {
            normalizedEmail = EmailNormalizer.normalize(request.email());
        } catch (IllegalArgumentException exception) {
            throw new BadCredentialsException("Invalid credentials");
        }

        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(normalizedEmail, request.password()));
        UserProfile profile = identityService.findByEmail(authentication.getName())
                .orElseThrow(() -> new UsernameNotFoundException("Invalid credentials"));
        if (profile.status() != UserStatus.ACTIVE) {
            throw new BadCredentialsException("Invalid credentials");
        }

        sessionAuthenticationStrategy.onAuthentication(authentication, httpRequest, httpResponse);
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, httpRequest, httpResponse);
        httpRequest.getSession(true).setAttribute(
                AuthenticatedSessionFilter.AUTHENTICATED_AT_ATTRIBUTE, Instant.now().toEpochMilli());
        csrfTokenRepository.saveToken(null, httpRequest, httpResponse);

        return AccountResponse.from(profile);
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        new SecurityContextLogoutHandler().logout(
                httpRequest, httpResponse, SecurityContextHolder.getContext().getAuthentication());
        csrfTokenRepository.saveToken(null, httpRequest, httpResponse);
        SessionCookieSupport.clearSessionCookie(httpResponse, secureSessionCookie);
        return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
    }
}
