package com.triage.repository;

import com.triage.domain.Incident;
import com.triage.domain.IncidentStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface IncidentRepository extends JpaRepository<Incident, UUID> {

    /** Candidates a new ticket might belong to: open, and still warm. */
    @Query("""
            select i from Incident i
            where i.tenantId = :tenantId
              and i.status = com.triage.domain.IncidentStatus.OPEN
              and i.lastSeenAt >= :since
            order by i.lastSeenAt desc
            """)
    List<Incident> findActiveSince(@Param("tenantId") String tenantId, @Param("since") Instant since);

    List<Incident> findByTenantIdOrderByLastSeenAtDesc(String tenantId, Pageable pageable);

    long countByTenantIdAndStatus(String tenantId, IncidentStatus status);

    /** Open incidents nobody has touched since the cut-off, for auto-close. */
    @Query("""
            select i from Incident i
            where i.status = com.triage.domain.IncidentStatus.OPEN
              and i.lastSeenAt < :before
            """)
    List<Incident> findStale(@Param("before") Instant before);
}
