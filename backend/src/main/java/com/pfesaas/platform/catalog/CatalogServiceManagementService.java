package com.pfesaas.platform.catalog;

import com.pfesaas.platform.identity.IdentityService;
import com.pfesaas.platform.identity.PlatformRole;
import com.pfesaas.platform.shared.exception.AccessDeniedDomainException;
import com.pfesaas.platform.shared.exception.EntityNotFoundException;
import com.pfesaas.platform.catalog.persistence.CatalogServiceJpaEntity;
import com.pfesaas.platform.catalog.persistence.CatalogServiceRepository;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CatalogServiceManagementService {

    private final CatalogServiceRepository catalogServiceRepository;
    private final IdentityService identityService;

    public CatalogServiceManagementService(
            CatalogServiceRepository catalogServiceRepository, IdentityService identityService) {
        this.catalogServiceRepository = catalogServiceRepository;
        this.identityService = identityService;
    }

    @Transactional
    public CatalogServiceItem create(UUID actorUserId, String name, String description) {
        requireSuperAdmin(actorUserId);
        Instant now = Instant.now();
        CatalogServiceItem item = new CatalogServiceItem(
                UUID.randomUUID(), name, description, CatalogServiceStatus.ACTIVE, now, now);
        return catalogServiceRepository.save(CatalogServiceJpaEntity.fromDomain(item)).toDomain();
    }

    @Transactional(readOnly = true)
    public List<CatalogServiceItem> list(UUID actorUserId) {
        requireSuperAdmin(actorUserId);
        return catalogServiceRepository.findAllByOrderByCreatedAtAscIdAsc().stream()
                .map(CatalogServiceJpaEntity::toDomain)
                .toList();
    }

    @Transactional
    public CatalogServiceItem update(UUID actorUserId, UUID serviceId, String name, String description) {
        requireSuperAdmin(actorUserId);
        CatalogServiceJpaEntity entity = findService(serviceId);
        CatalogServiceItem updated = entity.toDomain().withDetails(name, description, Instant.now());
        entity.update(updated);
        return catalogServiceRepository.save(entity).toDomain();
    }

    @Transactional
    public CatalogServiceItem updateStatus(UUID actorUserId, UUID serviceId, CatalogServiceStatus status) {
        requireSuperAdmin(actorUserId);
        CatalogServiceJpaEntity entity = findService(serviceId);
        entity.update(entity.toDomain().withStatus(status, Instant.now()));
        return catalogServiceRepository.save(entity).toDomain();
    }

    private CatalogServiceJpaEntity findService(UUID serviceId) {
        Objects.requireNonNull(serviceId, "serviceId is required");
        return catalogServiceRepository.findById(serviceId)
                .orElseThrow(() -> new EntityNotFoundException("Catalog service"));
    }

    private void requireSuperAdmin(UUID actorUserId) {
        Objects.requireNonNull(actorUserId, "actorUserId is required");
        if (!identityService.hasPlatformRole(actorUserId, PlatformRole.SUPER_ADMIN)) {
            throw new AccessDeniedDomainException();
        }
    }
}
