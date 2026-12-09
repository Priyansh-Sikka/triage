package com.triage.sla;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.triage.domain.PriorityLabel;
import com.triage.domain.SlaPolicy;
import com.triage.domain.Ticket;
import com.triage.repository.SlaPolicyRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SlaServiceTest {

    @Mock
    private SlaPolicyRepository policies;

    private SlaService slaService;

    @BeforeEach
    void setUp() {
        slaService = new SlaService(policies);
    }

    private static SlaPolicy policy(PriorityLabel label, int minutes, int warnPercent) {
        SlaPolicy policy = new SlaPolicy();
        policy.setTenantId("acme");
        policy.setPriorityLabel(label);
        policy.setFirstResponseMinutes(minutes);
        policy.setWarnAtPercent((short) warnPercent);
        return policy;
    }

    @Test
    @DisplayName("a tenant's own policy beats the global default")
    void tenantPolicyWins() {
        when(policies.findByTenantIdAndPriorityLabel("acme", PriorityLabel.P1))
                .thenReturn(Optional.of(policy(PriorityLabel.P1, 5, 80)));

        assertThat(slaService.policyFor("acme", PriorityLabel.P1).getFirstResponseMinutes())
                .isEqualTo(5);
    }

    @Test
    @DisplayName("falls back to the '*' default when the tenant has no policy")
    void fallsBackToDefaultRow() {
        when(policies.findByTenantIdAndPriorityLabel("acme", PriorityLabel.P2))
                .thenReturn(Optional.empty());
        when(policies.findByTenantIdAndPriorityLabel(SlaPolicy.DEFAULT_TENANT, PriorityLabel.P2))
                .thenReturn(Optional.of(policy(PriorityLabel.P2, 60, 80)));

        assertThat(slaService.policyFor("acme", PriorityLabel.P2).getFirstResponseMinutes())
                .isEqualTo(60);
    }

    @Test
    @DisplayName("a missing seed still produces a deadline rather than none")
    void hardcodedFallback() {
        when(policies.findByTenantIdAndPriorityLabel(any(), any())).thenReturn(Optional.empty());

        assertThat(slaService.policyFor("acme", PriorityLabel.P1).getFirstResponseMinutes())
                .isEqualTo(15);
        assertThat(slaService.policyFor("acme", PriorityLabel.P4).getFirstResponseMinutes())
                .isEqualTo(4320);
    }

    @Test
    @DisplayName("P1 is due in 15 minutes and warns at 12")
    void appliesDeadline() {
        when(policies.findByTenantIdAndPriorityLabel(any(), eq(PriorityLabel.P1)))
                .thenReturn(Optional.empty());

        Instant created = Instant.parse("2026-01-01T10:00:00Z");
        Ticket ticket = new Ticket();
        ticket.setTenantId("acme");
        ticket.setCreatedAt(created);

        slaService.applyDeadline(ticket, PriorityLabel.P1);

        assertThat(ticket.getDueAt()).isEqualTo(created.plus(Duration.ofMinutes(15)));
        assertThat(ticket.getWarnAt()).isEqualTo(created.plus(Duration.ofMinutes(12)));
    }

    @Test
    @DisplayName("the warning always lands before the deadline, even on a tight budget")
    void warnBeforeDue() {
        SlaPolicy tight = policy(PriorityLabel.P1, 1, 80);
        Instant start = Instant.now();

        assertThat(tight.warnFrom(start)).isBeforeOrEqualTo(tight.dueFrom(start));
    }

    @Test
    @DisplayName("a first response stops the clock")
    void respondingMeetsTheSla() {
        Ticket ticket = new Ticket();
        Instant at = Instant.now();

        ticket.markResponded(at);

        assertThat(ticket.getFirstResponseAt()).isEqualTo(at);
        assertThat(ticket.getSlaState()).isEqualTo(com.triage.domain.SlaState.MET);
    }

    @Test
    @DisplayName("responding after a breach does not rewrite history")
    void lateResponseStaysBreached() {
        Ticket ticket = new Ticket();
        ticket.setSlaState(com.triage.domain.SlaState.BREACHED);

        ticket.markResponded(Instant.now());

        assertThat(ticket.getSlaState()).isEqualTo(com.triage.domain.SlaState.BREACHED);
    }
}
