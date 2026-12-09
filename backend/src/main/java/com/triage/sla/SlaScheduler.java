package com.triage.sla;

import com.triage.action.ActionPayload;
import com.triage.domain.AlertKind;
import com.triage.domain.Analysis;
import com.triage.domain.Category;
import com.triage.domain.SlaState;
import com.triage.domain.Ticket;
import com.triage.domain.TicketEvent;
import com.triage.domain.TicketEventType;
import com.triage.incident.IncidentDetector;
import com.triage.notify.Alert;
import com.triage.notify.AlertService;
import com.triage.assignment.AssignmentService;
import com.triage.repository.AnalysisRepository;
import com.triage.repository.TicketEventRepository;
import com.triage.repository.TicketRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Every minute: nudge the assignee on tickets running out of time, escalate the
 * ones that have run out, and close incidents that have gone quiet.
 *
 * <p>Three things keep this safe under more than one instance: an advisory lock
 * so only one instance sweeps, {@code FOR UPDATE SKIP LOCKED} on the queries so
 * rows cannot be picked up twice, and the alert_log unique key so a duplicate
 * e-mail is impossible even if the first two fail.
 */
@Component
public class SlaScheduler {

    private static final Logger log = LoggerFactory.getLogger(SlaScheduler.class);
    private static final int BATCH = 200;

    private final TicketRepository ticketRepository;
    private final AnalysisRepository analysisRepository;
    private final TicketEventRepository eventRepository;
    private final AlertService alertService;
    private final AssignmentService assignmentService;
    private final IncidentDetector incidentDetector;
    private final SchedulerLock schedulerLock;
    private final boolean enabled;

    public SlaScheduler(
            TicketRepository ticketRepository,
            AnalysisRepository analysisRepository,
            TicketEventRepository eventRepository,
            AlertService alertService,
            AssignmentService assignmentService,
            IncidentDetector incidentDetector,
            SchedulerLock schedulerLock,
            @Value("${triage.sla.sweep-enabled:true}") boolean enabled) {
        this.ticketRepository = ticketRepository;
        this.analysisRepository = analysisRepository;
        this.eventRepository = eventRepository;
        this.alertService = alertService;
        this.assignmentService = assignmentService;
        this.incidentDetector = incidentDetector;
        this.schedulerLock = schedulerLock;
        this.enabled = enabled;
    }

    @Scheduled(fixedRateString = "${triage.sla.sweep-interval-ms:60000}")
    public void sweep() {
        if (!enabled) {
            return;
        }
        try {
            schedulerLock.runExclusively(this::runSweep);
        } catch (Exception e) {
            log.error("SLA sweep failed", e);
        }
    }

    void runSweep() {
        Instant now = Instant.now();
        int warned = warnApproaching(now);
        int breached = escalateOverdue(now);
        int closed = incidentDetector.closeStale();
        if (warned + breached + closed > 0) {
            log.info("SLA sweep: {} warned, {} breached, {} incidents closed", warned, breached, closed);
        }
    }

    /** 80% of the way to the deadline with no reply: nudge the assignee. */
    @Transactional
    int warnApproaching(Instant now) {
        List<Ticket> due = ticketRepository.lockDueForWarning(now, BATCH);
        for (Ticket ticket : due) {
            ticket.setSlaState(SlaState.WARNED);
            String recipient = ticket.getAssignee() != null ? ticket.getAssignee().getEmail() : null;

            alertService.send(new Alert(
                    ticket.getTenantId(),
                    AlertKind.SLA_WARNING,
                    ticket.getId().toString(),
                    recipient,
                    "[Triage] %s response due in %s — %s".formatted(
                            ticket.getPriorityLabel(), remaining(now, ticket.getDueAt()), shortTitle(ticket)),
                    warningBody(ticket, now),
                    payload(ticket, AlertKind.SLA_WARNING)));

            eventRepository.save(TicketEvent.of(
                    ticket, TicketEventType.SLA_WARNED, "sla-scheduler",
                    "Warned at " + now + "; due " + ticket.getDueAt()));
        }
        ticketRepository.saveAll(due);
        return due.size();
    }

    /** Deadline missed: mark it and escalate to the team lead. */
    @Transactional
    int escalateOverdue(Instant now) {
        List<Ticket> overdue = ticketRepository.lockBreached(now, BATCH);
        for (Ticket ticket : overdue) {
            ticket.setSlaState(SlaState.BREACHED);

            Category category = analysisRepository.findByTicketId(ticket.getId())
                    .map(Analysis::getCategory)
                    .map(SlaScheduler::toCategory)
                    .orElse(Category.OTHER);

            String recipient = assignmentService.leadFor(ticket.getTenantId(), category)
                    .map(com.triage.domain.Agent::getEmail)
                    .orElseGet(() -> ticket.getAssignee() != null ? ticket.getAssignee().getEmail() : null);

            alertService.send(new Alert(
                    ticket.getTenantId(),
                    AlertKind.SLA_BREACH,
                    ticket.getId().toString(),
                    recipient,
                    "[Triage] BREACHED %s — %s".formatted(ticket.getPriorityLabel(), shortTitle(ticket)),
                    breachBody(ticket, now),
                    payload(ticket, AlertKind.SLA_BREACH)));

            eventRepository.save(TicketEvent.of(
                    ticket, TicketEventType.SLA_BREACHED, "sla-scheduler",
                    "Breached at " + now + "; was due " + ticket.getDueAt()));
        }
        ticketRepository.saveAll(overdue);
        return overdue.size();
    }

    private static Category toCategory(String raw) {
        try {
            return Category.valueOf(raw);
        } catch (IllegalArgumentException e) {
            return Category.OTHER;
        }
    }

    private ActionPayload payload(Ticket ticket, AlertKind kind) {
        return new ActionPayload(
                kind,
                ticket.getId(),
                ticket.getIncident() != null ? ticket.getIncident().getId() : null,
                ticket.getTenantId(),
                ticket.getChannel().name(),
                ticket.getPriority() == null ? 0 : ticket.getPriority(),
                ticket.getPriorityLabel() == null ? null : ticket.getPriorityLabel().name(),
                null,
                shortTitle(ticket),
                ticket.getPriorityReason(),
                ticket.getDueAt(),
                ticket.getAssignee() != null ? ticket.getAssignee().getEmail() : null);
    }

    private static String warningBody(Ticket ticket, Instant now) {
        return """
               A ticket is approaching its first-response deadline.

               Priority : %s (%s/10)
               Channel  : %s
               Due      : %s  (in %s)
               Assignee : %s

               %s
               """.formatted(
                ticket.getPriorityLabel(),
                ticket.getPriority(),
                ticket.getChannel(),
                ticket.getDueAt(),
                remaining(now, ticket.getDueAt()),
                ticket.getAssignee() != null ? ticket.getAssignee().getName() : "unassigned",
                shortTitle(ticket));
    }

    private static String breachBody(Ticket ticket, Instant now) {
        return """
               A first-response deadline has been missed.

               Priority : %s (%s/10)
               Channel  : %s
               Was due  : %s  (%s ago)
               Assignee : %s

               %s
               """.formatted(
                ticket.getPriorityLabel(),
                ticket.getPriority(),
                ticket.getChannel(),
                ticket.getDueAt(),
                remaining(ticket.getDueAt(), now),
                ticket.getAssignee() != null ? ticket.getAssignee().getName() : "unassigned",
                shortTitle(ticket));
    }

    private static String remaining(Instant from, Instant to) {
        if (from == null || to == null) {
            return "unknown";
        }
        long minutes = Math.max(0, Duration.between(from, to).toMinutes());
        if (minutes < 60) {
            return minutes + "m";
        }
        return (minutes / 60) + "h " + (minutes % 60) + "m";
    }

    private static String shortTitle(Ticket ticket) {
        String basis = ticket.getSubject() != null && !ticket.getSubject().isBlank()
                ? ticket.getSubject()
                : ticket.getContent();
        String oneLine = basis.replaceAll("\\s+", " ").trim();
        return oneLine.length() > 140 ? oneLine.substring(0, 137) + "..." : oneLine;
    }
}
