package com.triage.api.dto;

import com.triage.domain.AgentRole;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AgentRequest(
        @NotBlank @Size(max = 128) String name,
        @NotBlank @Email @Size(max = 255) String email,
        @NotBlank @Size(max = 64) String team,
        AgentRole role) {}
