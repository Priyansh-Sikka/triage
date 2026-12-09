package com.triage.api.dto;

import com.triage.domain.Analysis;
import com.triage.domain.Ticket;
import java.time.Instant;
import java.util.UUID;

/** A ticket as the queue shows it. */
public record TicketView(
        UUID id,
        String channel,
        String status,
        String slaState,
        Integer priority,
        String priorityLabel,
        String category,
        String summary,
        String subject,
        String customerId,
        String customerPlan,
        UUID incidentId,
        String assignee,
        Instant createdAt,
        Instant dueAt,
        Instant firstResponseAt,
        boolean needsReview,
        boolean reviewed,
        int piiMasked) {

    public static TicketView of(Ticket t, Analysis a) {
        return new TicketView(
                t.getId(),
                t.getChannel().name(),
                t.getStatus().name(),
                t.getSlaState().name(),
                t.getPriority(),
                t.getPriorityLabel() == null ? null : t.getPriorityLabel().name(),
                a == null ? null : a.getCategory(),
                a == null ? null : a.getSummary(),
                t.getSubject(),
                t.getCustomerId(),
                t.getCustomerPlan().name(),
                t.getIncident() == null ? null : t.getIncident().getId(),
                t.getAssignee() == null ? null : t.getAssignee().getEmail(),
                t.getCreatedAt(),
                t.getDueAt(),
                t.getFirstResponseAt(),
                t.isNeedsReview(),
                t.getReviewedAt() != null,
                t.getRedactionCount());
    }
}
