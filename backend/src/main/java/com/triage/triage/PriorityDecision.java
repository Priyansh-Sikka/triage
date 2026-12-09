package com.triage.triage;

import com.triage.domain.PriorityLabel;
import java.util.List;

/**
 * The final priority for a ticket, with the audit trail of how it got there.
 * {@code reason} is shown in the UI so an agent can see why the queue is
 * ordered the way it is — and argue with it.
 */
public record PriorityDecision(
        int priority,
        PriorityLabel label,
        int aiScore,
        List<String> appliedRules,
        boolean needsReview) {

    public String reason() {
        return String.join("; ", appliedRules);
    }
}
