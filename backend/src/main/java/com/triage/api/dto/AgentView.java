package com.triage.api.dto;

import com.triage.domain.Agent;
import java.util.UUID;

public record AgentView(UUID id, String name, String email, String team, String role, boolean active) {

    public static AgentView of(Agent a) {
        return new AgentView(a.getId(), a.getName(), a.getEmail(), a.getTeam(), a.getRole().name(), a.isActive());
    }
}
