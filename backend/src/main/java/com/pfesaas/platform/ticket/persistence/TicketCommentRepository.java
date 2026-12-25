package com.pfesaas.platform.ticket.persistence;

import com.pfesaas.platform.ticket.TicketCommentActivityProjection;
import com.pfesaas.platform.ticket.TicketCommentViewProjection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TicketCommentRepository extends JpaRepository<TicketCommentJpaEntity, UUID> {

    @Query("""
            select new com.pfesaas.platform.ticket.TicketCommentViewProjection(
                comment.id,
                comment.tenantId,
                comment.ticketId,
                comment.content,
                comment.visibility,
                comment.createdAt,
                comment.updatedAt,
                author.id,
                authorUser.displayName,
                authorUser.email)
            from TicketCommentJpaEntity comment
            join MembershipJpaEntity author
                on author.id = comment.authorMembershipId and author.tenantId = comment.tenantId
            join UserJpaEntity authorUser on authorUser.id = author.userId
            where comment.tenantId = :tenantId
              and comment.ticketId = :ticketId
              and comment.id = :commentId
            """)
    Optional<TicketCommentViewProjection> findCommentViewById(
            @Param("tenantId") UUID tenantId,
            @Param("ticketId") UUID ticketId,
            @Param("commentId") UUID commentId);

    @Query(
            value = """
                    select new com.pfesaas.platform.ticket.TicketCommentViewProjection(
                        comment.id,
                        comment.tenantId,
                        comment.ticketId,
                        comment.content,
                        comment.visibility,
                        comment.createdAt,
                        comment.updatedAt,
                        author.id,
                        authorUser.displayName,
                        authorUser.email)
                    from TicketCommentJpaEntity comment
                    join MembershipJpaEntity author
                        on author.id = comment.authorMembershipId and author.tenantId = comment.tenantId
                    join UserJpaEntity authorUser on authorUser.id = author.userId
                    where comment.tenantId = :tenantId
                      and comment.ticketId = :ticketId
                      and (:includeInternal = true or comment.visibility = com.pfesaas.platform.ticket.TicketCommentVisibility.PUBLIC)
                    """,
            countQuery = """
                    select count(comment)
                    from TicketCommentJpaEntity comment
                    where comment.tenantId = :tenantId
                      and comment.ticketId = :ticketId
                      and (:includeInternal = true or comment.visibility = com.pfesaas.platform.ticket.TicketCommentVisibility.PUBLIC)
                    """)
    Page<TicketCommentViewProjection> findVisibleComments(
            @Param("tenantId") UUID tenantId,
            @Param("ticketId") UUID ticketId,
            @Param("includeInternal") boolean includeInternal,
            Pageable pageable);

    @Query("""
            select new com.pfesaas.platform.ticket.TicketCommentActivityProjection(
                comment.ticketId,
                count(comment.id),
                max(comment.updatedAt))
            from TicketCommentJpaEntity comment
            where comment.tenantId = :tenantId
              and comment.ticketId in :ticketIds
              and (:includeInternal = true or comment.visibility = 'PUBLIC')
            group by comment.ticketId
            """)
    List<TicketCommentActivityProjection> findActivityByTicketIds(
            @Param("tenantId") UUID tenantId,
            @Param("ticketIds") List<UUID> ticketIds,
            @Param("includeInternal") boolean includeInternal);
}
