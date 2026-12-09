package com.triage.service;

import com.triage.api.dto.CorrectionRequest;
import com.triage.api.dto.IncidentView;
import com.triage.api.dto.TicketDetailView;
import com.triage.api.dto.TicketView;
import com.triage.domain.Agent;
import com.triage.domain.Analysis;
import com.triage.domain.Incident;
import com.triage.domain.SlaState;
import com.triage.domain.Ticket;
import com.triage.domain.TicketEvent;
import com.triage.domain.TicketEventType;
import com.triage.domain.TicketStatus;
import com.triage.repository.AgentRepository;
import com.triage.repository.AnalysisRepository;
import com.triage.repository.IncidentRepository;
import com.triage.repository.TicketEventRepository;
import com.triage.repository.TicketRepository;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Read and workflow operations an agent performs on tickets. */
@Service
public class TicketService {

    private final TicketRepository ticketRepository;
    private final AnalysisRepository analysisRepository;
    private final TicketEventRepository eventRepository;
    private final IncidentRepository incidentRepository;
    private final AgentRepository agentRepository;

    public TicketService(
            TicketRepository ticketRepository,
            AnalysisRepository analysisRepository,
            TicketEventRepository eventRepository,
            IncidentRepository incidentRepository,
            AgentRepository agentRepository) {
        this.ticketRepository = ticketRepository;
        this.analysisRepository = analysisRepository;
        this.eventRepository = eventRepository;
        this.incidentRepository = incidentRepository;
        this.agentRepository = agentRepository;
    }

    /**
     * The queue, ordered by priority. Filtering happens in memory on a bounded
     * page rather than in SQL: the queue a human looks at is tens of rows, and
     * a combinatorial set of optional predicates in JPQL costs more in
     * readability than it saves here.
     */
    @Transactional(readOnly = true)
    public List<TicketView> queue(String tenantId, int limit, String channel, String label, String status) {
        List<Ticket> tickets = ticketRepository.findQueue(tenantId, PageRequest.of(0, clamp(limit)));
        Map<UUID, Analysis> analyses = analysesFor(tickets);
        return tickets.stream()
                .filter(t -> channel == null || t.getChannel().name().equalsIgnoreCase(channel))
                .filter(t -> label == null
                        || (t.getPriorityLabel() != null && t.getPriorityLabel().name().equalsIgnoreCase(label)))
                .filter(t -> status == null || t.getStatus().name().equalsIgnoreCase(status))
                .map(t -> TicketView.of(t, analyses.get(t.getId())))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<TicketView> recent(String tenantId, int limit) {
        List<Ticket> tickets = ticketRepository.findRecent(tenantId, PageRequest.of(0, clamp(limit)));
        Map<UUID, Analysis> analyses = analysesFor(tickets);
        return tickets.stream().map(t -> TicketView.of(t, analyses.get(t.getId()))).toList();
    }

    @Transactional(readOnly = true)
    public Optional<TicketDetailView> detail(UUID id) {
        return ticketRepository.findDetailed(id).map(ticket -> TicketDetailView.of(
                ticket,
                analysisRepository.findByTicketId(id).orElse(null),
                eventRepository.findForTicket(id)));
    }

    /** First human reply: stops the SLA clock. */
    @Transactional
    public Optional<TicketDetailView> markResponded(UUID id, String actor) {
        return ticketRepository.findDetailed(id).map(ticket -> {
            ticket.markResponded(Instant.now());
            eventRepository.save(TicketEvent.of(ticket, TicketEventType.RESPONDED, actor, null));
            ticketRepository.save(ticket);
            return detailOf(ticket);
        });
    }

    @Transactional
    public Optional<TicketDetailView> resolve(UUID id, String actor) {
        return ticketRepository.findDetailed(id).map(ticket -> {
            ticket.markResponded(Instant.now());
            ticket.setStatus(TicketStatus.RESOLVED);
            eventRepository.save(TicketEvent.of(ticket, TicketEventType.RESOLVED, actor, null));
            ticketRepository.save(ticket);
            return detailOf(ticket);
        });
    }

    @Transactional
    public Optional<TicketDetailView> assign(UUID id, UUID agentId, String actor) {
        Optional<Agent> agent = agentRepository.findById(agentId);
        if (agent.isEmpty()) {
            return Optional.empty();
        }
        return ticketRepository.findDetailed(id).map(ticket -> {
            ticket.setAssignee(agent.get());
            eventRepository.save(TicketEvent.of(
                    ticket, TicketEventType.ASSIGNED, actor, "Reassigned to " + agent.get().getEmail()));
            ticketRepository.save(ticket);
            return detailOf(ticket);
        });
    }

    /**
     * Record what a human thought the ticket was. This is what makes the
     * accuracy figure on the dashboard a measurement rather than a claim.
     */
    @Transactional
    public Optional<TicketDetailView> correct(UUID id, CorrectionRequest request) {
        return ticketRepository.findDetailed(id).map(ticket -> {
            if (request.category() != null) {
                ticket.setHumanCategory(request.category().name());
            }
            if (request.priority() != null) {
                ticket.setHumanPriority(request.priority());
            }
            ticket.setReviewedAt(Instant.now());
            ticket.setReviewedBy(request.reviewedBy() == null ? "agent" : request.reviewedBy());
            ticket.setNeedsReview(false);

            Analysis analysis = analysisRepository.findByTicketId(id).orElse(null);
            String detail = "AI said %s/%s, human said %s/%s".formatted(
                    analysis == null ? "?" : analysis.getCategory(),
                    ticket.getPriority(),
                    ticket.getHumanCategory(),
                    ticket.getHumanPriority());
            eventRepository.save(TicketEvent.of(
                    ticket, TicketEventType.CORRECTED, ticket.getReviewedBy(), detail));
            ticketRepository.save(ticket);
            return detailOf(ticket);
        });
    }

    @Transactional(readOnly = true)
    public List<IncidentView> incidents(String tenantId, int limit) {
        return incidentRepository
                .findByTenantIdOrderByLastSeenAtDesc(tenantId, PageRequest.of(0, clamp(limit)))
                .stream()
                .map(i -> IncidentView.of(i, List.of()))
                .toList();
    }

    @Transactional(readOnly = true)
    public Optional<IncidentView> incident(UUID id) {
        return incidentRepository.findById(id).map(incident -> {
            List<Ticket> tickets = ticketRepository.findByIncidentIdOrderByCreatedAtAsc(id);
            Map<UUID, Analysis> analyses = analysesFor(tickets);
            return IncidentView.of(
                    incident,
                    tickets.stream().map(t -> TicketView.of(t, analyses.get(t.getId()))).toList());
        });
    }

    @Transactional
    public Optional<IncidentView> resolveIncident(UUID id) {
        return incidentRepository.findById(id).map(incident -> {
            incident.resolve(Instant.now());
            incidentRepository.save(incident);
            return IncidentView.of(incident, List.of());
        });
    }

    /** Tickets whose deadline has already gone, for the "at risk" panel. */
    @Transactional(readOnly = true)
    public long breachedCount(String tenantId) {
        return ticketRepository.countByTenantIdAndSlaState(tenantId, SlaState.BREACHED);
    }

    private TicketDetailView detailOf(Ticket ticket) {
        return TicketDetailView.of(
                ticket,
                analysisRepository.findByTicketId(ticket.getId()).orElse(null),
                eventRepository.findForTicket(ticket.getId()));
    }

    /** One query for the whole page, rather than one per row. */
    private Map<UUID, Analysis> analysesFor(List<Ticket> tickets) {
        if (tickets.isEmpty()) {
            return Map.of();
        }
        List<UUID> ids = tickets.stream().map(Ticket::getId).toList();
        Map<UUID, Analysis> byTicket = new HashMap<>();
        for (Analysis analysis : analysisRepository.findByTicketIdIn(ids)) {
            byTicket.put(analysis.getTicket().getId(), analysis);
        }
        return byTicket;
    }

    private static int clamp(int limit) {
        return Math.min(Math.max(limit, 1), 200);
    }
}
