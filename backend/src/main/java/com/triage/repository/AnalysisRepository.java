package com.erdem.triage.repository;

import com.erdem.triage.domain.Analysis;
import com.erdem.triage.repository.projection.CategoryCount;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AnalysisRepository extends JpaRepository<Analysis, UUID> {

    long countByFromCacheTrue();

    @Query("select avg(a.urgencyScore) from Analysis a")
    Double averageUrgency();

    @Query("select a.category as category, count(a) as count from Analysis a group by a.category order by count(a) desc")
    List<CategoryCount> countByCategory();
}
