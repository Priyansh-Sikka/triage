package com.triage.service;

import com.triage.action.ActionPayload;
import com.triage.ai.AnalysisResult;
import com.triage.assignment.AssignmentService;
import com.triage.channel.InboundMessage;
import com.triage.domain.Agent;
import com.triage.domain.AlertKind;
import com.triage.domain.Analysis;
import com.triage.domain.Category;
import com.triage.domain.Incident;
import com.triage.domain.Ticket;
import com.triage.domain.TicketEvent;
import com.triage.domain.TicketEventType;
import com.triage.domain.TicketStatus;
import com.triage.incident.IncidentDetector;
import com.triage.incident.IncidentMatch;
import com.triage.notify.Alert;
import com.triage.notify.AlertService;
import com.triage.privacy.Redaction;
import com.triage.repository.AnalysisRepository;
import com.triage.repository.TicketEventRepository;
import com.triage.repository.TicketRepository;
import com.triage.sla.SlaService;
import com.triage.support.Hashing;
import com.triage.triage.PriorityContext;
import com.triage.triage.PriorityDecision;
import com.triage.triage.PriorityPolicy;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The transactional half of triage.
 *
 * <p>Split out from {@link TriageService} on purpose. Spring's {@code
 * @Transactional} works through a proxy, so a method calling its own
 * annotated method runs with no transaction at all — a silent bug that only
 * shows up as partially-written data under failure. Keeping the orchestration
 * (which must stay outside a transaction while the model is called) in one
 * bean and the database work in another makes the boundary real.
 */
@Service
public class TriageWorkflow {

    private final TicketRepository ticketRepository;
    private final AnalysisRepository analysisRepository;
    private final TicketEventRepository eventRepository;
    private final PriorityPolicy priorityPolicy;
    private final IncidentDetector incidentDetector;
    private final SlaService slaService;
    private final AssignmentService assignmentService;
    private final AlertService alertService;
    private final int urgencyThreshold;

    public TriageWorkflow(
            TicketRepository ticketRepository,
            AnalysisRepository analysisRepository,
            TicketEventRepository eventRepository,
            PriorityPolicy priorityPolicy,
            IncidentDetector incidentDetector,
            SlaService slaService,
            AssignmentService assignmentService,
            AlertService alertService,
            @Value("${triage.actions.urgency-threshold}") int urgencyThreshold) {
        this.ticketRepository = ticketRepository;
        this.analysisRepository = analysisRepository;
        this.eventRepository = eventRepository;
        this.priorityPolicy = priorityPolicy;
        this.incidentDetector = incidentDetector;
        this.slaService = slaService;
        this.assignmentService = assignmentService;
        this.alertService = alertService;
        this.urgencyThreshold = urgencyThreshold;
    }

    /** Everything after the model call: one short transaction. */
    @Transactional
    public TriageOutcome complete(
            java.util.UUID ticketId,
            InboundMessage message,
            Redaction redaction,
            AnalysisResult result,
            boolean analysisFailed) {

        Ticket ticket = ticketRepository.findById(ticketId).orElseThrow();

        // 1. Priority from the model's score plus the business rules.
        PriorityContext context = new PriorityContext(
                message.plan(), redaction.text(), false, analysisFailed);
        PriorityDecision decision = priorityPolicy.decide(result, context);
        apply(ticket, decision);

        // 2. Incident grouping. Membership is itself a priority input, so when
        //    a ticket joins one the decision is taken again with that known.
        IncidentMatch match = incidentDetector.place(ticket, result.category().name());
        if (match.matched()) {
            decision = priorityPolicy.decide(result, context.withIncident(true));
            apply(ticket, decision);
            eventRepository.save(TicketEvent.of(
                    ticket, TicketEventType.INCIDENT_LINKED, "system",
                    "Linked to incident " + match.incident().getId()));
            raiseAbsorbed(match, decision);
        }

        // 3. Deadline, then owner.
        slaService.applyDeadline(ticket, decision.label());
        Optional<Agent> assignee = assignmentService.nextAssignee(ticket.getTenantId(), result.category());
        assignee.ifPresent(agent -> {
            ticket.setAssignee(agent);
            eventRepository.save(TicketEvent.of(
                    ticket, TicketEventType.ASSIGNED, "system", "Assigned to " + agent.getEmail()));
        });

        // 4. Persist the model's own output alongside the final decision.
        Analysis analysis = analysisRepository.save(Analysis.of(
                ticket,
                result.urgencyScore(),
                result.category().name(),
                result.summary(),
                result.reason(),
                result.model(),
                result.fromCache(),
                result.latencyMs()));

        ticket.setStatus(analysisFailed ? TicketStatus.FAILED : TicketStatus.ANALYZED);
        eventRepository.save(TicketEvent.of(
                ticket, TicketEventType.TRIAGED, "system", decision.reason()));

        // 5. Alert — once per incident, or once per urgent standalone ticket.
        boolean alerted = raiseAlerts(ticket, result, decision, match, assignee.orElse(null));
        if (alerted) {
            ticket.setStatus(TicketStatus.ACTIONED);
        }
        ticketRepository.save(ticket);

        return new TriageOutcome(
                ticket.getId(),
                analysis.getId(),
                result.urgencyScore(),
                decision.priority(),
                decision.label(),
                decision.reason(),
                result.category(),
                result.summary(),
                result.reason(),
                match.matched() ? match.incident().getId() : null,
                match.newlyOpened(),
                ticket.getDueAt(),
                assignee.map(Agent::getEmail).orElse(null),
                result.fromCache(),
                alerted,
                decision.needsReview(),
                redaction.maskedCount(),
                false);
    }

    /**
     * The messages that arrived before anyone knew there was an incident were
     * triaged on their own merits. Once the pattern is visible they are part of
     * the same outage, so they get the same priority and the same deadline —
     * otherwise the queue shows one P1 and several P3s for one event, and an
     * agent working top-down would miss most of it.
     */
    private void raiseAbsorbed(IncidentMatch match, PriorityDecision decision) {
        for (Ticket sibling : match.absorbed()) {
            apply(sibling, decision);
            slaService.applyDeadline(sibling, decision.label());
            // The clock restarts from the original arrival, not from now: the
            // customer has been waiting since they wrote in.
            eventRepository.save(TicketEvent.of(
                    sibling, TicketEventType.INCIDENT_LINKED, "system",
                    "Re-prioritised to " + decision.label() + " — incident "
                            + match.incident().getId()));
            ticketRepository.save(sibling);
        }
    }

    /**
     * An incident pages on-call once, however many tickets it swallows — that
     * is the entire point of grouping. A standalone ticket pages only if it
     * clears the urgency threshold.
     */
    private boolean raiseAlerts(
            Ticket ticket,
            AnalysisResult result,
            PriorityDecision decision,
            IncidentMatch match,
            Agent assignee) {

        if (match.matched()) {
            Incident incident = match.incident();
            if (!match.shouldAlert() || incident.isAlerted()) {
                return false;
            }
            incident.setAlerted(true);
            return alertService.send(new Alert(
                    ticket.getTenantId(),
                    AlertKind.INCIDENT,
                    incident.getId().toString(),
                    assignee != null ? assignee.getEmail() : null,
                    "[Triage] INCIDENT — %d related reports: %s".formatted(
                            incident.getTicketCount(), incident.getTitle()),
                    incidentBody(incident, ticket),
                    payload(AlertKind.INCIDENT, ticket, result, decision, assignee)));
        }

        if (decision.priority() < urgencyThreshold) {
            return false;
        }
        return alertService.send(new Alert(
                ticket.getTenantId(),
                AlertKind.URGENT,
                ticket.getId().toString(),
                assignee != null ? assignee.getEmail() : null,
                "[Triage] %s — %s".formatted(decision.label(), result.category()),
                urgentBody(ticket, result, decision),
                payload(AlertKind.URGENT, ticket, result, decision, assignee)));
    }

    @Transactional(readOnly = true)
    public TriageOutcome summarise(Ticket ticket) {
        Analysis analysis = analysisRepository.findByTicketId(ticket.getId()).orElse(null);
        return new TriageOutcome(
                ticket.getId(),
                analysis != null ? analysis.getId() : null,
                analysis != null ? analysis.getUrgencyScore() : 0,
                ticket.getPriority() == null ? 0 : ticket.getPriority(),
                ticket.getPriorityLabel(),
                ticket.getPriorityReason(),
                analysis != null ? toCategory(analysis.getCategory()) : Category.OTHER,
                analysis != null ? analysis.getSummary() : null,
                analysis != null ? analysis.getReason() : null,
                ticket.getIncident() != null ? ticket.getIncident().getId() : null,
                false,
                ticket.getDueAt(),
                ticket.getAssignee() != null ? ticket.getAssignee().getEmail() : null,
                analysis != null && analysis.isFromCache(),
                false,
                ticket.isNeedsReview(),
                ticket.getRedactionCount(),
                true);
    }

    @Transactional
    public Ticket saveReceived(InboundMessage message, Redaction redaction) {
        Ticket ticket = ticketRepository.save(Ticket.create(
                message.tenantId(),
                message.channel(),
                message.externalId(),
                message.customerId(),
                message.plan(),
                message.subject(),
                redaction.text(),
                Hashing.sha256(redaction.text()),
                redaction.maskedCount(),
                message.source()));
        eventRepository.save(TicketEvent.of(
                ticket, TicketEventType.CREATED, message.channel().name(),
                redaction.hasPii() ? redaction.maskedCount() + " PII span(s) masked" : null));
        return ticket;
    }

    private static void apply(Ticket ticket, PriorityDecision decision) {
        ticket.setPriority(decision.priority());
        ticket.setPriorityLabel(decision.label());
        ticket.setPriorityReason(decision.reason());
        ticket.setNeedsReview(decision.needsReview());
    }

    private static Category toCategory(String raw) {
        try {
            return Category.valueOf(raw);
        } catch (IllegalArgumentException | NullPointerException e) {
            return Category.OTHER;
        }
    }

    private ActionPayload payload(
            AlertKind kind, Ticket ticket, AnalysisResult result,
            PriorityDecision decision, Agent assignee) {
        return new ActionPayload(
                kind,
                ticket.getId(),
                ticket.getIncident() != null ? ticket.getIncident().getId() : null,
                ticket.getTenantId(),
                ticket.getChannel().name(),
                decision.priority(),
                decision.label().name(),
                result.category().name(),
                result.summary(),
                decision.reason(),
                ticket.getDueAt(),
                assignee != null ? assignee.getEmail() : null);
    }

    private static String urgentBody(Ticket ticket, AnalysisResult result, PriorityDecision decision) {
        return """
               An urgent ticket was triaged.

               Priority : %s (%d/10, model said %d/10)
               Why      : %s
               Category : %s
               Channel  : %s
               Due      : %s

               Summary  : %s
               Model's reasoning: %s
               """.formatted(
                decision.label(), decision.priority(), decision.aiScore(), decision.reason(),
                result.category(), ticket.getChannel(), ticket.getDueAt(),
                result.summary(), result.reason());
    }

    private static String incidentBody(Incident incident, Ticket latest) {
        return """
               Multiple related reports have arrived in a short window.

               Incident : %s
               Reports  : %d
               Category : %s
               Opened   : %s

               Latest message:
               %s

               Further reports will be attached to this incident instead of
               paging again.
               """.formatted(
                incident.getTitle(), incident.getTicketCount(), incident.getCategory(),
                incident.getOpenedAt(), latest.getContent());
    }

    @Transactional(readOnly = true)
    public Optional<TriageOutcome> findDuplicate(InboundMessage message) {
        if (message.externalId() == null || message.externalId().isBlank()) {
            return Optional.empty();
        }
        return ticketRepository
                .findByTenantIdAndChannelAndExternalId(
                        message.tenantId(), message.channel(), message.externalId())
                .map(this::summarise);
    }
}
