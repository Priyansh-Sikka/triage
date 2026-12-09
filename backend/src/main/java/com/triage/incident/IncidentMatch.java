package com.triage.incident;

import com.triage.domain.Incident;
import com.triage.domain.Ticket;
import java.util.List;

/**
 * What the detector decided about one ticket.
 *
 * @param incident    the incident it belongs to, or null if it stands alone
 * @param newlyOpened true when this ticket's arrival is what opened the incident
 * @param shouldAlert true when on-call must be paged now — set once per
 *                    incident, no matter how many tickets follow
 * @param absorbed    the earlier tickets pulled into a newly-opened incident.
 *                    They were triaged before anyone knew they were part of
 *                    something bigger, so the caller re-prioritises them;
 *                    leaving them at their original priority would show one
 *                    P1 and a handful of P3s for a single outage.
 */
public record IncidentMatch(
        Incident incident, boolean newlyOpened, boolean shouldAlert, List<Ticket> absorbed) {

    public static IncidentMatch none() {
        return new IncidentMatch(null, false, false, List.of());
    }

    public static IncidentMatch joined(Incident incident) {
        return new IncidentMatch(incident, false, false, List.of());
    }

    public boolean matched() {
        return incident != null;
    }
}
