package com.triage.api.dto;

import com.triage.domain.Analysis;
import com.triage.domain.Ticket;
import com.triage.domain.TicketEvent;
import java.time.Instant;
import java.util.List;

/** The full ticket page: message, the model's reasoning, the rules, the history. */
public record TicketDetailView(
        TicketView ticket,
        String content,
        String priorityReason,
        Integer aiUrgencyScore,
        String aiReason,
        String model,
        Boolean fromCache,
        Integer latencyMs,
        String humanCategory,
        Integer humanPriority,
        Instant reviewedAt,
        String reviewedBy,
        List<EventView> history) {

    public record EventView(String type, String actor, String detail, Instant at) {
        public static EventView of(TicketEvent e) {
            return new EventView(e.getType().name(), e.getActor(), e.getDetail(), e.getCreatedAt());
        }
    }

    public static TicketDetailView of(Ticket t, Analysis a, List<TicketEvent> events) {
        return new TicketDetailView(
                TicketView.of(t, a),
                t.getContent(),
                t.getPriorityReason(),
                a == null ? null : a.getUrgencyScore(),
                a == null ? null : a.getReason(),
                a == null ? null : a.getModel(),
                a == null ? null : a.isFromCache(),
                a == null ? null : a.getLatencyMs(),
                t.getHumanCategory(),
                t.getHumanPriority(),
                t.getReviewedAt(),
                t.getReviewedBy(),
                events.stream().map(EventView::of).toList());
    }
}
