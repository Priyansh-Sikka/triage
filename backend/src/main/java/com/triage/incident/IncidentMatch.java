package com.triage.incident;

import com.triage.domain.Incident;

/**
 * What the detector decided about one ticket.
 *
 * @param incident   the incident it belongs to, or null if it stands alone
 * @param newlyOpened true when this ticket's arrival is what opened the incident
 * @param shouldAlert true when on-call must be paged now — set once per
 *                    incident, no matter how many tickets follow
 */
public record IncidentMatch(Incident incident, boolean newlyOpened, boolean shouldAlert) {

    public static IncidentMatch none() {
        return new IncidentMatch(null, false, false);
    }

    public boolean matched() {
        return incident != null;
    }
}
