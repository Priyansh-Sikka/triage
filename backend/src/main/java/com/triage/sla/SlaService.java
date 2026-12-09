package com.triage.sla;

import com.triage.domain.PriorityLabel;
import com.triage.domain.SlaPolicy;
import com.triage.domain.Ticket;
import com.triage.repository.SlaPolicyRepository;
import java.time.Instant;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Puts a clock on every ticket: when a first response is due, and when to warn
 * before it is.
 *
 * <p>A tenant's own policy wins; otherwise the {@code '*'} rows seeded by
 * Flyway apply. If even those are missing the code falls back to hard-coded
 * bands, so a misconfigured database degrades to "every ticket still has a
 * deadline" rather than "no ticket has one".
 */
@Service
public class SlaService {

    private final SlaPolicyRepository policies;

    public SlaService(SlaPolicyRepository policies) {
        this.policies = policies;
    }

    @Transactional(readOnly = true)
    public SlaPolicy policyFor(String tenantId, PriorityLabel label) {
        return policies.findByTenantIdAndPriorityLabel(tenantId, label)
                .or(() -> policies.findByTenantIdAndPriorityLabel(SlaPolicy.DEFAULT_TENANT, label))
                .orElseGet(() -> fallback(label));
    }

    /** Start the clock. Called once, when the ticket is triaged. */
    public void applyDeadline(Ticket ticket, PriorityLabel label) {
        SlaPolicy policy = policyFor(ticket.getTenantId(), label);
        Instant start = ticket.getCreatedAt() != null ? ticket.getCreatedAt() : Instant.now();
        ticket.setDueAt(policy.dueFrom(start));
        ticket.setWarnAt(policy.warnFrom(start));
    }

    public Optional<SlaPolicy> tenantOverride(String tenantId, PriorityLabel label) {
        return policies.findByTenantIdAndPriorityLabel(tenantId, label);
    }

    private static SlaPolicy fallback(PriorityLabel label) {
        SlaPolicy policy = new SlaPolicy();
        policy.setTenantId(SlaPolicy.DEFAULT_TENANT);
        policy.setPriorityLabel(label);
        policy.setWarnAtPercent((short) 80);
        policy.setFirstResponseMinutes(switch (label) {
            case P1 -> 15;
            case P2 -> 60;
            case P3 -> 1440;
            case P4 -> 4320;
        });
        return policy;
    }
}
