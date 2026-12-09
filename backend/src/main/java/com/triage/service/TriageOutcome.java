package com.triage.service;

import com.triage.domain.Category;
import com.triage.domain.PriorityLabel;
import java.time.Instant;
import java.util.UUID;

/** What the caller gets back after one message has been triaged end to end. */
public record TriageOutcome(
        UUID ticketId,
        UUID analysisId,
        int aiUrgencyScore,
        int priority,
        PriorityLabel priorityLabel,
        String priorityReason,
        Category category,
        String summary,
        String reason,
        UUID incidentId,
        boolean incidentOpened,
        Instant dueAt,
        String assignee,
        boolean fromCache,
        boolean alerted,
        boolean needsReview,
        int redactionCount,
        boolean duplicate) {

    /** The answer for a message that had already been ingested. */
    public static TriageOutcome duplicateOf(TriageOutcome original) {
        return new TriageOutcome(
                original.ticketId(), original.analysisId(), original.aiUrgencyScore(),
                original.priority(), original.priorityLabel(), original.priorityReason(),
                original.category(), original.summary(), original.reason(),
                original.incidentId(), false, original.dueAt(), original.assignee(),
                original.fromCache(), false, original.needsReview(),
                original.redactionCount(), true);
    }
}
