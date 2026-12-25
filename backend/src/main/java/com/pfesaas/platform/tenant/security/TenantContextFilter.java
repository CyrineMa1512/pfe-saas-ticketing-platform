package com.pfesaas.platform.tenant.security;

import com.pfesaas.platform.identity.auth.security.AuthenticatedUserPrincipal;
import com.pfesaas.platform.shared.exception.AccessDeniedDomainException;
import com.pfesaas.platform.shared.exception.EntityNotFoundException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

public final class TenantContextFilter extends OncePerRequestFilter {

    public static final String TENANT_ID_HEADER = "X-Tenant-ID";
    private static final String TENANT_ROUTE_PREFIX = "/api/v1/tenants/";

    private final TenantContextService tenantContextService;

    public TenantContextFilter(TenantContextService tenantContextService) {
        this.tenantContextService = tenantContextService;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        TenantContextHolder.clear();
        try {
            UUID tenantId;
            try {
                tenantId = selectedTenantId(request);
            } catch (IllegalArgumentException exception) {
                response.sendError(HttpServletResponse.SC_NOT_FOUND);
                return;
            }
            if (tenantId == null) {
                filterChain.doFilter(request, response);
                return;
            }

            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            if (authentication == null
                    || !authentication.isAuthenticated()
                    || !(authentication.getPrincipal() instanceof AuthenticatedUserPrincipal principal)) {
                response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
                return;
            }

            TenantContext context;
            try {
                context = tenantContextService.establish(principal.userId(), tenantId);
            } catch (AccessDeniedDomainException | EntityNotFoundException exception) {
                response.sendError(HttpServletResponse.SC_NOT_FOUND);
                return;
            }

            TenantContextHolder.setContext(context);
            if (context.tenantStatus() == com.pfesaas.platform.tenant.TenantStatus.SUSPENDED
                    && !isReadOnlyMethod(request.getMethod())) {
                response.sendError(HttpServletResponse.SC_FORBIDDEN);
                return;
            }

            filterChain.doFilter(request, response);
        } finally {
            TenantContextHolder.clear();
        }
    }

    private UUID selectedTenantId(HttpServletRequest request) {
        String path = request.getRequestURI();
        String contextPath = request.getContextPath();
        if (!contextPath.isEmpty() && path.startsWith(contextPath)) {
            path = path.substring(contextPath.length());
        }

        UUID pathTenantId = tenantIdFromPath(path);
        String header = request.getHeader(TENANT_ID_HEADER);
        UUID headerTenantId = header == null ? null : UUID.fromString(header.strip());
        if (pathTenantId != null && headerTenantId != null && !pathTenantId.equals(headerTenantId)) {
            throw new IllegalArgumentException("Tenant selectors do not match");
        }
        return pathTenantId != null ? pathTenantId : headerTenantId;
    }

    private UUID tenantIdFromPath(String path) {
        if (!path.startsWith(TENANT_ROUTE_PREFIX)) {
            return null;
        }
        String remainder = path.substring(TENANT_ROUTE_PREFIX.length());
        int nextSlash = remainder.indexOf('/');
        String tenantId = nextSlash < 0 ? remainder : remainder.substring(0, nextSlash);
        if (tenantId.isBlank()) {
            throw new IllegalArgumentException("Tenant route requires a tenant ID");
        }
        return UUID.fromString(tenantId);
    }

    private boolean isReadOnlyMethod(String method) {
        return "GET".equals(method) || "HEAD".equals(method) || "OPTIONS".equals(method);
    }
}
