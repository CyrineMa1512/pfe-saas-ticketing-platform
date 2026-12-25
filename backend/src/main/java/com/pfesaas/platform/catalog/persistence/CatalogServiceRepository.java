package com.pfesaas.platform.catalog.persistence;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CatalogServiceRepository extends JpaRepository<CatalogServiceJpaEntity, UUID> {

    List<CatalogServiceJpaEntity> findAllByOrderByCreatedAtAscIdAsc();
}
