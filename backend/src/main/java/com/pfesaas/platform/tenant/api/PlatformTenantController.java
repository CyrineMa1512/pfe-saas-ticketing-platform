package com.pfesaas.platform.tenant.api;

import com.pfesaas.platform.identity.auth.security.AuthenticatedUserPrincipal;
import com.pfesaas.platform.tenant.Tenant;
import com.pfesaas.platform.tenant.TenantService;
import com.pfesaas.platform.tenant.TenantStatus;
import jakarta.validation.Valid;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/platform/tenants")
public class PlatformTenantController {

    private final TenantService tenantService;

    public PlatformTenantController(TenantService tenantService) {
        this.tenantService = tenantService;
    }

    @PostMapping
    public ResponseEntity<TenantResponse> createTenant(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @Valid @RequestBody CreateTenantRequest request) {
        Tenant tenant = tenantService.createTenant(principal.userId(), request.name());
        return ResponseEntity.status(HttpStatus.CREATED).body(TenantResponse.from(tenant));
    }

    @GetMapping
    public List<TenantResponse> listTenants(@AuthenticationPrincipal AuthenticatedUserPrincipal principal) {
        return tenantService.listTenants(principal.userId()).stream()
                .map(TenantResponse::from)
                .toList();
    }

    @PatchMapping("/{tenantId}/suspend")
    public TenantResponse suspendTenant(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal, @PathVariable UUID tenantId) {
        return changeStatus(principal, tenantId, TenantStatus.SUSPENDED);
    }

    @PatchMapping("/{tenantId}/reactivate")
    public TenantResponse reactivateTenant(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal, @PathVariable UUID tenantId) {
        return changeStatus(principal, tenantId, TenantStatus.ACTIVE);
    }

    private TenantResponse changeStatus(
            AuthenticatedUserPrincipal principal, UUID tenantId, TenantStatus status) {
        Tenant tenant = tenantService.updateStatus(principal.userId(), tenantId, status, Instant.now());
        return TenantResponse.from(tenant);
    }
}
