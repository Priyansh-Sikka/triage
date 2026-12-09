package com.triage.action;

import com.triage.domain.AlertKind;
import java.time.Instant;
import java.util.UUID;

/** The JSON body delivered to a webhook. */
public record ActionPayload(
        AlertKind kind,
        UUID ticketId,
        UUID incidentId,
        String tenantId,
        String channel,
        int priority,
        String priorityLabel,
        String category,
        String summary,
        String reason,
        Instant dueAt,
        String assigneeEmail) {}
