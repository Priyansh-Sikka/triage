package com.triage.repository;

import com.triage.domain.ActionExecution;
import com.triage.domain.ActionStatus;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ActionExecutionRepository extends JpaRepository<ActionExecution, UUID> {

    long countByStatus(ActionStatus status);
}
