package com.triage.triage;

import com.triage.domain.CustomerPlan;

/** Everything the rules need beyond the model's own score. */
public record PriorityContext(
        CustomerPlan plan,
        String text,
        boolean partOfIncident,
        boolean analysisFailed) {

    public static PriorityContext of(CustomerPlan plan, String text) {
        return new PriorityContext(plan, text, false, false);
    }

    public PriorityContext withIncident(boolean inIncident) {
        return new PriorityContext(plan, text, inIncident, analysisFailed);
    }

    public PriorityContext failed() {
        return new PriorityContext(plan, text, partOfIncident, true);
    }
}
