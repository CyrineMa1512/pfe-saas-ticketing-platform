package com.pfesaas.platform.notification;

import com.pfesaas.platform.membership.persistence.MembershipJpaEntity;
import com.pfesaas.platform.membership.persistence.MembershipRepository;
import com.pfesaas.platform.notification.persistence.NotificationJpaEntity;
import com.pfesaas.platform.notification.persistence.NotificationRepository;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationService {

    private static final Map<NotificationType, NotificationText> TEXT = Map.of(
            NotificationType.TICKET_COMMENT,
            new NotificationText("New public comment", "A new public comment was added to one of your tickets."),
            NotificationType.TICKET_ASSIGNED,
            new NotificationText("Ticket assigned", "A ticket was assigned to you."),
            NotificationType.TICKET_STATUS_CHANGED,
            new NotificationText("Ticket status changed", "The status of one of your tickets changed."));

    private final NotificationRepository notificationRepository;
    private final MembershipRepository membershipRepository;

    public NotificationService(
            NotificationRepository notificationRepository, MembershipRepository membershipRepository) {
        this.notificationRepository = notificationRepository;
        this.membershipRepository = membershipRepository;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void notifyTicketCreator(
            UUID tenantId, UUID creatorMembershipId, UUID actorUserId, NotificationType type, UUID ticketId) {
        MembershipJpaEntity creator = membershipRepository
                .findByIdAndTenantId(creatorMembershipId, tenantId)
                .orElseThrow(NotificationNotFoundException::new);
        createForUser(creator.toDomain().userId(), tenantId, actorUserId, type, ticketId);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void notifyAssignedAgent(
            UUID tenantId, UUID assignedAgentUserId, UUID actorUserId, UUID ticketId) {
        createForUser(assignedAgentUserId, tenantId, actorUserId, NotificationType.TICKET_ASSIGNED, ticketId);
    }

    private void createForUser(
            UUID recipientUserId, UUID tenantId, UUID actorUserId, NotificationType type, UUID ticketId) {
        Objects.requireNonNull(recipientUserId, "recipientUserId is required");
        Objects.requireNonNull(actorUserId, "actorUserId is required");
        Objects.requireNonNull(type, "type is required");
        if (recipientUserId.equals(actorUserId)) {
            return;
        }
        NotificationText text = TEXT.get(type);
        InAppNotification notification = new InAppNotification(
                UUID.randomUUID(),
                recipientUserId,
                tenantId,
                type,
                text.title(),
                text.message(),
                ticketId,
                false,
                Instant.now());
        notificationRepository.saveAndFlush(NotificationJpaEntity.fromDomain(notification));
    }

    @Transactional(readOnly = true)
    public Page<InAppNotification> list(UUID recipientUserId, UUID tenantId, Pageable pageable) {
        return notificationRepository
                .findAllByTenantIdAndRecipientUserId(tenantId, recipientUserId, pageable)
                .map(NotificationJpaEntity::toDomain);
    }

    @Transactional(readOnly = true)
    public long unreadCount(UUID recipientUserId, UUID tenantId) {
        return notificationRepository.countByTenantIdAndRecipientUserIdAndReadFalse(tenantId, recipientUserId);
    }

    @Transactional
    public InAppNotification markRead(UUID recipientUserId, UUID tenantId, UUID notificationId) {
        NotificationJpaEntity notification = notificationRepository
                .findByIdAndTenantIdAndRecipientUserId(notificationId, tenantId, recipientUserId)
                .orElseThrow(NotificationNotFoundException::new);
        notification.markRead();
        return notificationRepository.saveAndFlush(notification).toDomain();
    }

    @Transactional
    public int markAllRead(UUID recipientUserId, UUID tenantId) {
        return notificationRepository.markAllRead(tenantId, recipientUserId);
    }

    private record NotificationText(String title, String message) {
    }
}
