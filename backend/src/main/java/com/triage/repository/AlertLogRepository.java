package com.triage.repository;

import com.triage.domain.AlertLog;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AlertLogRepository extends JpaRepository<AlertLog, UUID> {

    boolean existsByDedupeKey(String dedupeKey);

    long countByTenantId(String tenantId);
}
