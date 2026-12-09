package com.erdem.triage.repository;

import com.erdem.triage.domain.Ingestion;
import com.erdem.triage.domain.IngestionStatus;
import com.erdem.triage.repository.projection.RecentItem;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface IngestionRepository extends JpaRepository<Ingestion, UUID> {

    long countByStatus(IngestionStatus status);

    @Query("""
            select i.id as id,
                   i.tenantId as tenantId,
                   i.source as source,
                   i.status as status,
                   i.createdAt as createdAt,
                   a.urgencyScore as urgencyScore,
                   a.category as category,
                   a.summary as summary,
                   a.fromCache as fromCache
            from Ingestion i
            left join Analysis a on a.ingestion = i
            where i.tenantId = :tenantId
            order by i.createdAt desc
            """)
    List<RecentItem> findRecent(@Param("tenantId") String tenantId, Pageable pageable);
}
