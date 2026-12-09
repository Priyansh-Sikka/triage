package com.triage.api;

import com.triage.api.dto.AgentRequest;
import com.triage.api.dto.AgentView;
import com.triage.domain.Agent;
import com.triage.domain.AgentRole;
import com.triage.repository.AgentRepository;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/agents")
@Tag(name = "Agents", description = "Who tickets get routed to")
public class AgentController {

    private final AgentRepository agentRepository;

    public AgentController(AgentRepository agentRepository) {
        this.agentRepository = agentRepository;
    }

    @GetMapping
    public List<AgentView> list(
            @RequestHeader(name = "X-Tenant-Id", defaultValue = "default") String tenantId) {
        return agentRepository.findByTenantIdAndActiveTrueOrderByCreatedAtAsc(tenantId)
                .stream().map(AgentView::of).toList();
    }

    @PostMapping
    public ResponseEntity<AgentView> create(
            @RequestHeader(name = "X-Tenant-Id", defaultValue = "default") String tenantId,
            @Valid @RequestBody AgentRequest request) {
        Agent existing = agentRepository.findByTenantIdAndEmail(tenantId, request.email()).orElse(null);
        if (existing != null) {
            return ResponseEntity.ok(AgentView.of(existing));
        }
        Agent saved = agentRepository.save(Agent.of(
                tenantId,
                request.name(),
                request.email(),
                request.team(),
                request.role() == null ? AgentRole.AGENT : request.role()));
        return ResponseEntity.status(201).body(AgentView.of(saved));
    }
}
