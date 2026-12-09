package com.triage.demo;

import com.triage.channel.InboundMessage;
import com.triage.domain.Agent;
import com.triage.domain.AgentRole;
import com.triage.repository.AgentRepository;
import com.triage.service.TriageOutcome;
import com.triage.service.TriageService;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Replays sample traffic so the whole system can be demonstrated in a minute
 * without waiting for real customers to complain.
 *
 * <p>Honest about what it is: these messages are fixtures, but everything
 * downstream of them is the production path — the same redaction, the same
 * model call, the same grouping, the same deadlines and alerts.
 */
@Service
public class SimulatorService {

    private static final Logger log = LoggerFactory.getLogger(SimulatorService.class);

    private final TriageService triageService;
    private final AgentRepository agentRepository;

    public SimulatorService(TriageService triageService, AgentRepository agentRepository) {
        this.triageService = triageService;
        this.agentRepository = agentRepository;
    }

    public record SimulationResult(
            String scenario,
            int sent,
            int ticketsCreated,
            int incidentsOpened,
            int alertsFired,
            List<TriageOutcome> outcomes) {}

    public SimulationResult run(String tenantId, String scenarioName) {
        DemoScenario scenario = DemoScenario.byName(scenarioName);
        seedAgents(tenantId);

        List<TriageOutcome> outcomes = new ArrayList<>();
        int incidents = 0;
        int alerts = 0;

        for (DemoScenario.DemoMessage message : scenario.messages()) {
            try {
                TriageOutcome outcome = triageService.triage(new InboundMessage(
                        tenantId,
                        message.channel(),
                        "sim-" + UUID.randomUUID(),
                        message.customer(),
                        message.plan(),
                        message.subject(),
                        message.text(),
                        Instant.now(),
                        "simulator"));
                outcomes.add(outcome);
                if (outcome.incidentOpened()) {
                    incidents++;
                }
                if (outcome.alerted()) {
                    alerts++;
                }
            } catch (Exception e) {
                log.warn("Simulated message failed: {}", e.getMessage());
            }
        }
        return new SimulationResult(
                scenario.name(), scenario.messages().size(), outcomes.size(), incidents, alerts, outcomes);
    }

    /** A demo needs someone to route to; creating them is idempotent. */
    public List<Agent> seedAgents(String tenantId) {
        List<Agent> wanted = List.of(
                Agent.of(tenantId, "Priya Nair", "priya@triage.example", "support", AgentRole.AGENT),
                Agent.of(tenantId, "Daniel Okafor", "daniel@triage.example", "support", AgentRole.AGENT),
                Agent.of(tenantId, "Mei Lin", "mei@triage.example", "billing", AgentRole.AGENT),
                Agent.of(tenantId, "Tomas Vogel", "tomas@triage.example", "engineering", AgentRole.AGENT),
                Agent.of(tenantId, "Ana Costa", "ana@triage.example", "sales", AgentRole.AGENT),
                Agent.of(tenantId, "Ruth Adeyemi", "ruth@triage.example", "support", AgentRole.LEAD));

        List<Agent> all = new ArrayList<>();
        for (Agent agent : wanted) {
            all.add(agentRepository.findByTenantIdAndEmail(tenantId, agent.getEmail())
                    .orElseGet(() -> agentRepository.save(agent)));
        }
        return all;
    }
}
