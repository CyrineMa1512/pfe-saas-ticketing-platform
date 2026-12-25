package com.pfesaas.platform.catalog.api;

import com.pfesaas.platform.catalog.CatalogServiceItem;
import com.pfesaas.platform.catalog.CatalogServiceManagementService;
import com.pfesaas.platform.catalog.CatalogServiceStatus;
import com.pfesaas.platform.identity.auth.security.AuthenticatedUserPrincipal;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/platform/catalog/services")
public class PlatformCatalogServiceController {

    private final CatalogServiceManagementService catalogServiceManagementService;

    public PlatformCatalogServiceController(CatalogServiceManagementService catalogServiceManagementService) {
        this.catalogServiceManagementService = catalogServiceManagementService;
    }

    @PostMapping
    public ResponseEntity<CatalogServiceResponse> create(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @Valid @RequestBody CreateCatalogServiceRequest request) {
        CatalogServiceItem item =
                catalogServiceManagementService.create(principal.userId(), request.name(), request.description());
        return ResponseEntity.status(HttpStatus.CREATED).body(CatalogServiceResponse.from(item));
    }

    @GetMapping
    public List<CatalogServiceResponse> list(@AuthenticationPrincipal AuthenticatedUserPrincipal principal) {
        return catalogServiceManagementService.list(principal.userId()).stream()
                .map(CatalogServiceResponse::from)
                .toList();
    }

    @PutMapping("/{serviceId}")
    public CatalogServiceResponse update(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID serviceId,
            @Valid @RequestBody UpdateCatalogServiceRequest request) {
        return CatalogServiceResponse.from(catalogServiceManagementService.update(
                principal.userId(), serviceId, request.name(), request.description()));
    }

    @PatchMapping("/{serviceId}/activate")
    public CatalogServiceResponse activate(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal, @PathVariable UUID serviceId) {
        return changeStatus(principal, serviceId, CatalogServiceStatus.ACTIVE);
    }

    @PatchMapping("/{serviceId}/deactivate")
    public CatalogServiceResponse deactivate(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal, @PathVariable UUID serviceId) {
        return changeStatus(principal, serviceId, CatalogServiceStatus.INACTIVE);
    }

    private CatalogServiceResponse changeStatus(
            AuthenticatedUserPrincipal principal, UUID serviceId, CatalogServiceStatus status) {
        return CatalogServiceResponse.from(
                catalogServiceManagementService.updateStatus(principal.userId(), serviceId, status));
    }
}
