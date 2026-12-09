package com.triage.api.dto;

import com.triage.domain.Incident;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record IncidentView(
        UUID id,
        String title,
        String category,
        String status,
        int ticketCount,
        int maxPriority,
        boolean alerted,
        Instant openedAt,
        Instant lastSeenAt,
        Instant resolvedAt,
        List<TicketView> tickets) {

    public static IncidentView of(Incident i, List<TicketView> tickets) {
        return new IncidentView(
                i.getId(), i.getTitle(), i.getCategory(), i.getStatus().name(),
                i.getTicketCount(), i.getMaxPriority(), i.isAlerted(),
                i.getOpenedAt(), i.getLastSeenAt(), i.getResolvedAt(), tickets);
    }
}
