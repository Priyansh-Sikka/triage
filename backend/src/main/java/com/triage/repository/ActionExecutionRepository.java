package com.erdem.triage.repository;

import com.erdem.triage.domain.ActionExecution;
import com.erdem.triage.domain.ActionStatus;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ActionExecutionRepository extends JpaRepository<ActionExecution, UUID> {

    long countByStatus(ActionStatus status);
}
