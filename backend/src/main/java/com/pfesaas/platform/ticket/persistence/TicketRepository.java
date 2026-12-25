package com.pfesaas.platform.ticket.persistence;

import com.pfesaas.platform.ticket.TicketPriority;
import com.pfesaas.platform.ticket.TicketStatus;
import com.pfesaas.platform.ticket.TicketMemberInfoProjection;
import com.pfesaas.platform.ticket.TicketPriorityCountProjection;
import com.pfesaas.platform.ticket.TicketStatusCountProjection;
import com.pfesaas.platform.ticket.TicketSummaryProjection;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TicketRepository extends JpaRepository<TicketJpaEntity, UUID> {

    @Query("""
            select new com.pfesaas.platform.ticket.TicketStatusCountProjection(ticket.status, count(ticket.id))
            from TicketJpaEntity ticket
            where ticket.tenantId = :tenantId
            group by ticket.status
            """)
    List<TicketStatusCountProjection> countByStatusForTenant(@Param("tenantId") UUID tenantId);

    @Query("""
            select new com.pfesaas.platform.ticket.TicketPriorityCountProjection(ticket.priority, count(ticket.id))
            from TicketJpaEntity ticket
            where ticket.tenantId = :tenantId
            group by ticket.priority
            """)
    List<TicketPriorityCountProjection> countByPriorityForTenant(@Param("tenantId") UUID tenantId);

    @Query("""
            select new com.pfesaas.platform.ticket.TicketStatusCountProjection(ticket.status, count(ticket.id))
            from TicketJpaEntity ticket
            where ticket.tenantId = :tenantId and ticket.creatorMembershipId = :creatorMembershipId
            group by ticket.status
            """)
    List<TicketStatusCountProjection> countByStatusForCreator(
            @Param("tenantId") UUID tenantId, @Param("creatorMembershipId") UUID creatorMembershipId);

    long countByTenantIdAndAssignedMembershipId(UUID tenantId, UUID assignedMembershipId);

    long countByTenantIdAndAssignedMembershipIdIsNull(UUID tenantId);

    long countByTenantIdAndCreatorMembershipId(UUID tenantId, UUID creatorMembershipId);

    @Query("""
            select new com.pfesaas.platform.ticket.TicketSummaryProjection(
                ticket.id, ticket.title, ticket.status, ticket.priority, ticket.updatedAt)
            from TicketJpaEntity ticket
            where ticket.tenantId = :tenantId and ticket.creatorMembershipId = :creatorMembershipId
            order by ticket.updatedAt desc, ticket.id desc
            """)
    List<TicketSummaryProjection> findRecentByCreator(
            @Param("tenantId") UUID tenantId, @Param("creatorMembershipId") UUID creatorMembershipId,
            org.springframework.data.domain.Pageable pageable);

    @Query("""
            select new com.pfesaas.platform.ticket.TicketSummaryProjection(
                ticket.id, ticket.title, ticket.status, ticket.priority, ticket.updatedAt)
            from TicketJpaEntity ticket
            where ticket.tenantId = :tenantId and ticket.assignedMembershipId = :membershipId
            order by ticket.updatedAt desc, ticket.id desc
            """)
    List<TicketSummaryProjection> findRecentByAssignee(
            @Param("tenantId") UUID tenantId, @Param("membershipId") UUID membershipId,
            org.springframework.data.domain.Pageable pageable);

    @Query(
            value = """
                    select ticket
                    from TicketJpaEntity ticket
                    where ticket.tenantId = :tenantId
                      and (:status is null or ticket.status = :status)
                      and (:priority is null or ticket.priority = :priority)
                      and (:category is null or ticket.category = :category)
                      and (:assignedMembershipId is null or ticket.assignedMembershipId = :assignedMembershipId)
                      and (:search = '' or lower(ticket.title) like lower(concat('%', :search, '%'))
                           or lower(ticket.description) like lower(concat('%', :search, '%')))
                    """,
            countQuery = """
                    select count(ticket)
                    from TicketJpaEntity ticket
                    where ticket.tenantId = :tenantId
                      and (:status is null or ticket.status = :status)
                      and (:priority is null or ticket.priority = :priority)
                      and (:category is null or ticket.category = :category)
                      and (:assignedMembershipId is null or ticket.assignedMembershipId = :assignedMembershipId)
                      and (:search = '' or lower(ticket.title) like lower(concat('%', :search, '%'))
                           or lower(ticket.description) like lower(concat('%', :search, '%')))
                    """)
    Page<TicketJpaEntity> findAllTenantTickets(
            @Param("tenantId") UUID tenantId,
            @Param("status") TicketStatus status,
            @Param("priority") TicketPriority priority,
            @Param("category") String category,
            @Param("assignedMembershipId") UUID assignedMembershipId,
            @Param("search") String search,
            Pageable pageable);

    @Query(
            value = """
                    select ticket
                    from TicketJpaEntity ticket
                    where ticket.tenantId = :tenantId
                      and ticket.creatorMembershipId = :creatorMembershipId
                      and (:status is null or ticket.status = :status)
                      and (:priority is null or ticket.priority = :priority)
                      and (:category is null or ticket.category = :category)
                      and (:assignedMembershipId is null or ticket.assignedMembershipId = :assignedMembershipId)
                      and (:search = '' or lower(ticket.title) like lower(concat('%', :search, '%'))
                           or lower(ticket.description) like lower(concat('%', :search, '%')))
                    """,
            countQuery = """
                    select count(ticket)
                    from TicketJpaEntity ticket
                    where ticket.tenantId = :tenantId
                      and ticket.creatorMembershipId = :creatorMembershipId
                      and (:status is null or ticket.status = :status)
                      and (:priority is null or ticket.priority = :priority)
                      and (:category is null or ticket.category = :category)
                      and (:assignedMembershipId is null or ticket.assignedMembershipId = :assignedMembershipId)
                      and (:search = '' or lower(ticket.title) like lower(concat('%', :search, '%'))
                           or lower(ticket.description) like lower(concat('%', :search, '%')))
                    """)
    Page<TicketJpaEntity> findAllTenantTicketsCreatedByMembership(
            @Param("tenantId") UUID tenantId,
            @Param("creatorMembershipId") UUID creatorMembershipId,
            @Param("status") TicketStatus status,
            @Param("priority") TicketPriority priority,
            @Param("category") String category,
            @Param("assignedMembershipId") UUID assignedMembershipId,
            @Param("search") String search,
            Pageable pageable);

    Optional<TicketJpaEntity> findByIdAndTenantId(UUID id, UUID tenantId);

    Optional<TicketJpaEntity> findByIdAndTenantIdAndCreatorMembershipId(
            UUID id, UUID tenantId, UUID creatorMembershipId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select ticket
            from TicketJpaEntity ticket
            where ticket.id = :id and ticket.tenantId = :tenantId
            """)
    Optional<TicketJpaEntity> findByIdAndTenantIdForUpdate(
            @Param("id") UUID id, @Param("tenantId") UUID tenantId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select ticket
            from TicketJpaEntity ticket
            where ticket.id = :id
              and ticket.tenantId = :tenantId
              and ticket.creatorMembershipId = :creatorMembershipId
            """)
    Optional<TicketJpaEntity> findByIdAndTenantIdAndCreatorMembershipIdForUpdate(
            @Param("id") UUID id,
            @Param("tenantId") UUID tenantId,
            @Param("creatorMembershipId") UUID creatorMembershipId);

    long countByTenantIdAndStatusIn(UUID tenantId, List<TicketStatus> statuses);

    @Query("""
            select new com.pfesaas.platform.ticket.TicketMemberInfoProjection(
                ticket.id,
                creator.id,
                creatorUser.displayName,
                creatorUser.email,
                assignee.id,
                assigneeUser.displayName,
                assigneeUser.email)
            from TicketJpaEntity ticket
            join MembershipJpaEntity creator
                on creator.id = ticket.creatorMembershipId and creator.tenantId = ticket.tenantId
            join UserJpaEntity creatorUser on creatorUser.id = creator.userId
            left join MembershipJpaEntity assignee
                on assignee.id = ticket.assignedMembershipId and assignee.tenantId = ticket.tenantId
            left join UserJpaEntity assigneeUser on assigneeUser.id = assignee.userId
            where ticket.tenantId = :tenantId and ticket.id in :ticketIds
            """)
    List<TicketMemberInfoProjection> findMemberInfoByTenantAndTicketIds(
            @Param("tenantId") UUID tenantId, @Param("ticketIds") List<UUID> ticketIds);

    List<TicketJpaEntity> findAllByTenantId(UUID tenantId);
}
