package com.triage.repository;

import com.triage.domain.Analysis;
import com.triage.repository.projection.CategoryCount;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AnalysisRepository extends JpaRepository<Analysis, UUID> {

    long countByFromCacheTrue();

    Optional<Analysis> findByTicketId(UUID ticketId);

    /** Batch lookup for list views — one query instead of one per row. */
    List<Analysis> findByTicketIdIn(Collection<UUID> ticketIds);

    @Query("select count(a) from Analysis a where a.ticket.tenantId = :tenantId and a.fromCache = true")
    long countCacheHits(@Param("tenantId") String tenantId);

    @Query("select count(a) from Analysis a where a.ticket.tenantId = :tenantId")
    long countForTenant(@Param("tenantId") String tenantId);

    @Query("""
            select a.category as category, count(a) as count
            from Analysis a
            where a.ticket.tenantId = :tenantId
            group by a.category
            order by count(a) desc
            """)
    List<CategoryCount> countByCategory(@Param("tenantId") String tenantId);
}
