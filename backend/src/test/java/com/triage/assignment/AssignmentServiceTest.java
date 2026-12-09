package com.triage.assignment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import com.triage.domain.Agent;
import com.triage.domain.AgentRole;
import com.triage.domain.Category;
import com.triage.repository.AgentRepository;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AssignmentServiceTest {

    @Mock
    private AgentRepository agents;

    @Mock
    private StringRedisTemplate redis;

    @Mock
    private ValueOperations<String, String> valueOps;

    private AssignmentService service;
    private final AtomicLong counter = new AtomicLong();

    @BeforeEach
    void setUp() {
        when(redis.opsForValue()).thenReturn(valueOps);
        when(valueOps.increment(anyString())).thenAnswer(i -> counter.incrementAndGet());
        service = new AssignmentService(agents, redis);
    }

    private static Agent agent(String email, String team, AgentRole role) {
        return Agent.of("acme", email, email, team, role);
    }

    @Test
    @DisplayName("category picks the team")
    void routesByCategory() {
        assertThat(service.teamFor(Category.BILLING)).isEqualTo("billing");
        assertThat(service.teamFor(Category.BUG_REPORT)).isEqualTo("engineering");
        assertThat(service.teamFor(Category.SALES_LEAD)).isEqualTo("sales");
        assertThat(service.teamFor(Category.FEEDBACK)).isEqualTo("support");
    }

    @Test
    @DisplayName("round-robin hands out each agent in turn before repeating")
    void roundRobin() {
        when(agents.findByTenantIdAndTeamAndActiveTrueOrderByCreatedAtAsc("acme", "billing"))
                .thenReturn(List.of(
                        agent("a@x.example", "billing", AgentRole.AGENT),
                        agent("b@x.example", "billing", AgentRole.AGENT),
                        agent("c@x.example", "billing", AgentRole.AGENT)));

        List<String> picked = List.of(
                service.nextAssignee("acme", Category.BILLING).orElseThrow().getEmail(),
                service.nextAssignee("acme", Category.BILLING).orElseThrow().getEmail(),
                service.nextAssignee("acme", Category.BILLING).orElseThrow().getEmail(),
                service.nextAssignee("acme", Category.BILLING).orElseThrow().getEmail());

        assertThat(picked.subList(0, 3)).containsExactlyInAnyOrder(
                "a@x.example", "b@x.example", "c@x.example");
        assertThat(picked.get(3)).isEqualTo(picked.get(0));
    }

    @Test
    @DisplayName("an empty team falls back to anyone active")
    void fallsBackToAnyAgent() {
        when(agents.findByTenantIdAndTeamAndActiveTrueOrderByCreatedAtAsc(anyString(), anyString()))
                .thenReturn(List.of());
        when(agents.findByTenantIdAndActiveTrueOrderByCreatedAtAsc("acme"))
                .thenReturn(List.of(agent("only@x.example", "support", AgentRole.AGENT)));

        assertThat(service.nextAssignee("acme", Category.BILLING))
                .get()
                .extracting(Agent::getEmail)
                .isEqualTo("only@x.example");
    }

    @Test
    @DisplayName("a tenant with no agents assigns nobody rather than failing")
    void noAgentsAtAll() {
        when(agents.findByTenantIdAndTeamAndActiveTrueOrderByCreatedAtAsc(anyString(), anyString()))
                .thenReturn(List.of());
        when(agents.findByTenantIdAndActiveTrueOrderByCreatedAtAsc(anyString()))
                .thenReturn(List.of());

        assertThat(service.nextAssignee("acme", Category.BILLING)).isEmpty();
    }

    @Test
    @DisplayName("escalations go to the team lead, or any lead if the team has none")
    void leadLookup() {
        Agent lead = agent("lead@x.example", "billing", AgentRole.LEAD);
        when(agents.findFirstByTenantIdAndTeamAndRoleAndActiveTrue("acme", "billing", AgentRole.LEAD))
                .thenReturn(Optional.of(lead));

        assertThat(service.leadFor("acme", Category.BILLING)).contains(lead);

        when(agents.findFirstByTenantIdAndTeamAndRoleAndActiveTrue(anyString(), anyString(), any()))
                .thenReturn(Optional.empty());
        Agent anyLead = agent("boss@x.example", "support", AgentRole.LEAD);
        when(agents.findFirstByTenantIdAndRoleAndActiveTrue("acme", AgentRole.LEAD))
                .thenReturn(Optional.of(anyLead));

        assertThat(service.leadFor("acme", Category.BILLING)).contains(anyLead);
    }
}
