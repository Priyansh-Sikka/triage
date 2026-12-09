package com.triage.repository;

import com.triage.domain.Agent;
import com.triage.domain.AgentRole;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AgentRepository extends JpaRepository<Agent, UUID> {

    List<Agent> findByTenantIdAndTeamAndActiveTrueOrderByCreatedAtAsc(String tenantId, String team);

    List<Agent> findByTenantIdAndActiveTrueOrderByCreatedAtAsc(String tenantId);

    Optional<Agent> findFirstByTenantIdAndTeamAndRoleAndActiveTrue(
            String tenantId, String team, AgentRole role);

    Optional<Agent> findFirstByTenantIdAndRoleAndActiveTrue(String tenantId, AgentRole role);

    Optional<Agent> findByTenantIdAndEmail(String tenantId, String email);
}
