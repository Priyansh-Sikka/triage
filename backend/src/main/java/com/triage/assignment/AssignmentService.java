package com.triage.assignment;

import com.triage.domain.Agent;
import com.triage.domain.AgentRole;
import com.triage.domain.Category;
import com.triage.repository.AgentRepository;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

/**
 * Routes a ticket to a person: category picks the team, round-robin picks the
 * individual.
 *
 * <p>The rotation counter lives in Redis rather than in a field, so two app
 * instances cannot both hand ticket after ticket to the same agent — the
 * classic bug in a round-robin that keeps its cursor in memory.
 */
@Service
public class AssignmentService {

    private static final String FALLBACK_TEAM = "support";

    private static final Map<Category, String> TEAM_BY_CATEGORY = Map.of(
            Category.BILLING, "billing",
            Category.BUG_REPORT, "engineering",
            Category.SALES_LEAD, "sales",
            Category.SUPPORT_REQUEST, "support",
            Category.FEEDBACK, "support",
            Category.SPAM, "support",
            Category.OTHER, "support");

    private final AgentRepository agentRepository;
    private final StringRedisTemplate redis;

    public AssignmentService(AgentRepository agentRepository, StringRedisTemplate redis) {
        this.agentRepository = agentRepository;
        this.redis = redis;
    }

    public String teamFor(Category category) {
        return TEAM_BY_CATEGORY.getOrDefault(category, FALLBACK_TEAM);
    }

    /**
     * @return the next agent on the team's rotation, or any active agent if the
     *     team is empty, or empty when the tenant has configured no agents at all
     */
    public Optional<Agent> nextAssignee(String tenantId, Category category) {
        String team = teamFor(category);
        List<Agent> candidates =
                agentRepository.findByTenantIdAndTeamAndActiveTrueOrderByCreatedAtAsc(tenantId, team);

        if (candidates.isEmpty()) {
            candidates = agentRepository.findByTenantIdAndActiveTrueOrderByCreatedAtAsc(tenantId);
        }
        if (candidates.isEmpty()) {
            return Optional.empty();
        }

        long turn = nextTurn(tenantId, team);
        int index = (int) Math.floorMod(turn, candidates.size());
        return Optional.of(candidates.get(index));
    }

    /** Who an escalation goes to when a deadline is missed. */
    public Optional<Agent> leadFor(String tenantId, Category category) {
        return agentRepository
                .findFirstByTenantIdAndTeamAndRoleAndActiveTrue(tenantId, teamFor(category), AgentRole.LEAD)
                .or(() -> agentRepository.findFirstByTenantIdAndRoleAndActiveTrue(tenantId, AgentRole.LEAD));
    }

    private long nextTurn(String tenantId, String team) {
        String key = "assign:" + tenantId.toLowerCase(Locale.ROOT) + ":" + team;
        Long value = redis.opsForValue().increment(key);
        return value == null ? 0L : value - 1;
    }
}
