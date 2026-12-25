package com.pfesaas.platform.notification.persistence;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NotificationRepository extends JpaRepository<NotificationJpaEntity, UUID> {

    Page<NotificationJpaEntity> findAllByTenantIdAndRecipientUserId(
            UUID tenantId, UUID recipientUserId, Pageable pageable);

    long countByTenantIdAndRecipientUserIdAndReadFalse(UUID tenantId, UUID recipientUserId);

    Optional<NotificationJpaEntity> findByIdAndTenantIdAndRecipientUserId(
            UUID id, UUID tenantId, UUID recipientUserId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update NotificationJpaEntity notification
            set notification.read = true
            where notification.tenantId = :tenantId
              and notification.recipientUserId = :recipientUserId
              and notification.read = false
            """)
    int markAllRead(
            @Param("tenantId") UUID tenantId, @Param("recipientUserId") UUID recipientUserId);
}
