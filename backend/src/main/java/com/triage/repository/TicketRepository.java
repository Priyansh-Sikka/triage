package com.triage.repository;

import com.triage.domain.Channel;
import com.triage.domain.SlaState;
import com.triage.domain.Ticket;
import com.triage.domain.TicketStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TicketRepository extends JpaRepository<Ticket, UUID> {

    long countByStatus(TicketStatus status);

    long countByTenantId(String tenantId);

    long countByTenantIdAndStatus(String tenantId, TicketStatus status);

    long countByTenantIdAndSlaState(String tenantId, SlaState slaState);

    /** Idempotency: the same inbound message must never become two tickets. */
    Optional<Ticket> findByTenantIdAndChannelAndExternalId(
            String tenantId, Channel channel, String externalId);

    /**
     * Candidates for incident grouping.
     *
     * <p>Tickets whose analysis failed are deliberately included. They are real
     * customer messages, and if the model provider is down during an outage —
     * exactly when several incidents start — excluding them would switch
     * grouping off at the moment it matters most.
     */
    @Query("""
            select t from Ticket t
            where t.tenantId = :tenantId
              and t.incident is null
              and t.createdAt >= :since
            order by t.createdAt desc
            """)
    List<Ticket> findUngroupedSince(
            @Param("tenantId") String tenantId, @Param("since") Instant since, Pageable pageable);

    /**
     * Tickets past their warning threshold that nobody has replied to.
     * {@code SKIP LOCKED} lets several app instances sweep concurrently without
     * two of them picking up the same ticket.
     */
    @Query(value = """
            select * from ticket
            where sla_state = 'PENDING'
              and warn_at is not null
              and warn_at <= :now
              and first_response_at is null
            order by warn_at
            limit :batch
            for update skip locked
            """, nativeQuery = true)
    List<Ticket> lockDueForWarning(@Param("now") Instant now, @Param("batch") int batch);

    @Query(value = """
            select * from ticket
            where sla_state in ('PENDING', 'WARNED')
              and due_at is not null
              and due_at <= :now
              and first_response_at is null
            order by due_at
            limit :batch
            for update skip locked
            """, nativeQuery = true)
    List<Ticket> lockBreached(@Param("now") Instant now, @Param("batch") int batch);

    @Query("""
            select t from Ticket t
            left join fetch t.assignee
            left join fetch t.incident
            where t.id = :id
            """)
    Optional<Ticket> findDetailed(@Param("id") UUID id);

    @Query("""
            select t from Ticket t
            where t.tenantId = :tenantId
            order by coalesce(t.priority, 0) desc, t.createdAt desc
            """)
    List<Ticket> findQueue(@Param("tenantId") String tenantId, Pageable pageable);

    @Query("""
            select t from Ticket t
            where t.tenantId = :tenantId
            order by t.createdAt desc
            """)
    List<Ticket> findRecent(@Param("tenantId") String tenantId, Pageable pageable);

    List<Ticket> findByIncidentIdOrderByCreatedAtAsc(UUID incidentId);

    // ------------------------------------------------- accuracy measurement --

    @Query("select count(t) from Ticket t where t.tenantId = :tenantId and t.reviewedAt is not null")
    long countReviewed(@Param("tenantId") String tenantId);

    @Query("""
            select count(t) from Ticket t
            join Analysis a on a.ticket = t
            where t.tenantId = :tenantId
              and t.reviewedAt is not null
              and t.humanCategory is not null
              and t.humanCategory = a.category
            """)
    long countCategoryAgreements(@Param("tenantId") String tenantId);

    @Query("""
            select count(t) from Ticket t
            where t.tenantId = :tenantId
              and t.reviewedAt is not null
              and t.humanPriority is not null
              and t.priority is not null
              and abs(t.humanPriority - t.priority) <= 1
            """)
    long countPriorityAgreements(@Param("tenantId") String tenantId);

    @Query("""
            select cast(t.channel as string) as channel, count(t) as count
            from Ticket t
            where t.tenantId = :tenantId
            group by t.channel
            order by count(t) desc
            """)
    List<com.triage.repository.projection.ChannelCount> countByChannel(@Param("tenantId") String tenantId);

    @Query("select coalesce(sum(t.redactionCount), 0) from Ticket t where t.tenantId = :tenantId")
    long sumRedactions(@Param("tenantId") String tenantId);

    @Query("""
            select avg(cast(t.priority as double)) from Ticket t
            where t.tenantId = :tenantId and t.priority is not null
            """)
    Double averagePriority(@Param("tenantId") String tenantId);
}
