package com.triage.api;

import com.triage.api.dto.AgentView;
import com.triage.demo.SimulatorService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/simulator")
@Tag(name = "Simulator", description = "Replay sample traffic to demonstrate the system")
public class SimulatorController {

    private final SimulatorService simulatorService;

    public SimulatorController(SimulatorService simulatorService) {
        this.simulatorService = simulatorService;
    }

    @Operation(summary = "Replay a scenario: 'outage' (default) or 'mixed'")
    @PostMapping("/run")
    public SimulatorService.SimulationResult run(
            @RequestHeader(name = "X-Tenant-Id", defaultValue = "default") String tenantId,
            @RequestParam(defaultValue = "outage") String scenario) {
        return simulatorService.run(tenantId, scenario);
    }

    @Operation(summary = "Create the demo support team (idempotent)")
    @PostMapping("/seed-agents")
    public List<AgentView> seedAgents(
            @RequestHeader(name = "X-Tenant-Id", defaultValue = "default") String tenantId) {
        return simulatorService.seedAgents(tenantId).stream().map(AgentView::of).toList();
    }
}
