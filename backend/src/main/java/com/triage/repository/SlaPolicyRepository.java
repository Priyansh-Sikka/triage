package com.triage.repository;

import com.triage.domain.PriorityLabel;
import com.triage.domain.SlaPolicy;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SlaPolicyRepository extends JpaRepository<SlaPolicy, UUID> {

    Optional<SlaPolicy> findByTenantIdAndPriorityLabel(String tenantId, PriorityLabel label);

    List<SlaPolicy> findByTenantIdOrderByPriorityLabelAsc(String tenantId);
}
