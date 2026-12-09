package com.triage.api.dto;

import com.triage.service.TriageOutcome;
import java.time.Instant;
import java.util.UUID;

/** What an ingestion call returns: the decision, and how it was reached. */
public record TriageResponse(
        UUID ticketId,
        UUID analysisId,
        int priority,
        String priorityLabel,
        String priorityReason,
        int aiUrgencyScore,
        String category,
        String summary,
        String aiReason,
        UUID incidentId,
        boolean incidentOpened,
        Instant dueAt,
        String assignee,
        boolean fromCache,
        boolean alerted,
        boolean needsReview,
        int piiMasked,
        boolean duplicate) {

    public static TriageResponse from(TriageOutcome o) {
        return new TriageResponse(
                o.ticketId(),
                o.analysisId(),
                o.priority(),
                o.priorityLabel() == null ? null : o.priorityLabel().name(),
                o.priorityReason(),
                o.aiUrgencyScore(),
                o.category() == null ? null : o.category().name(),
                o.summary(),
                o.reason(),
                o.incidentId(),
                o.incidentOpened(),
                o.dueAt(),
                o.assignee(),
                o.fromCache(),
                o.alerted(),
                o.needsReview(),
                o.redactionCount(),
                o.duplicate());
    }
}
