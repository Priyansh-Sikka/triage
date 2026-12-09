package com.triage.incident;

import com.triage.domain.Incident;
import com.triage.domain.Ticket;
import com.triage.repository.IncidentRepository;
import com.triage.repository.TicketRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Groups a burst of related messages into one incident.
 *
 * <p>This is the thing a per-message classifier structurally cannot do. Each
 * of "checkout is broken", "can't pay" and "payment failing" looks like one
 * ordinary bug report on its own. Forty of them inside ten minutes is an
 * outage, and it is the single most valuable signal in a support queue.
 *
 * <p>The rule: a ticket joins an open incident when its terms overlap the
 * incident's fingerprint beyond a threshold. If it matches no incident, the
 * detector looks back over the window for similar ungrouped tickets, and once
 * enough of them exist it opens an incident and pulls them all in. On-call is
 * paged exactly once, when the incident opens.
 */
@Service
public class IncidentDetector {

    private static final Logger log = LoggerFactory.getLogger(IncidentDetector.class);

    /** Never scan more than this many recent tickets when looking for a cluster. */
    private static final int SCAN_LIMIT = 200;

    private final TicketRepository ticketRepository;
    private final IncidentRepository incidentRepository;
    private final TextSimilarity similarity;
    private final Duration window;
    private final double threshold;
    private final int minCluster;

    public IncidentDetector(
            TicketRepository ticketRepository,
            IncidentRepository incidentRepository,
            TextSimilarity similarity,
            @Value("${triage.incident.window}") Duration window,
            @Value("${triage.incident.similarity-threshold}") double threshold,
            @Value("${triage.incident.min-cluster-size}") int minCluster) {
        this.ticketRepository = ticketRepository;
        this.incidentRepository = incidentRepository;
        this.similarity = similarity;
        this.window = window;
        this.threshold = threshold;
        this.minCluster = minCluster;
    }

    /**
     * Place a freshly triaged ticket. Must run inside the caller's transaction:
     * it mutates both the ticket and the incident it joins.
     */
    @Transactional
    public IncidentMatch place(Ticket ticket, String category) {
        Instant now = Instant.now();
        Instant since = now.minus(window);
        List<String> tokens = similarity.tokenize(ticket.getContent());
        if (tokens.isEmpty()) {
            return IncidentMatch.none();
        }

        // 1. Does it belong to an incident that is already open?
        for (Incident open : incidentRepository.findActiveSince(ticket.getTenantId(), since)) {
            double score = similarity.similarity(tokens, similarity.tokenize(open.getSignature()));
            if (score >= threshold) {
                open.absorb(orZero(ticket.getPriority()), now);
                open.setSignature(mergeSignature(open.getSignature(), tokens));
                incidentRepository.save(open);
                ticket.setIncident(open);
                log.debug("Ticket {} joined incident {} (similarity {})", ticket.getId(), open.getId(), score);
                return IncidentMatch.joined(open);
            }
        }

        // 2. Otherwise: are there enough similar loose tickets to call it one?
        List<Ticket> siblings = new ArrayList<>();
        List<Ticket> candidates = ticketRepository.findUngroupedSince(
                ticket.getTenantId(), since, PageRequest.of(0, SCAN_LIMIT));
        for (Ticket candidate : candidates) {
            if (candidate.getId().equals(ticket.getId())) {
                continue;
            }
            if (similarity.similarity(tokens, similarity.tokenize(candidate.getContent())) >= threshold) {
                siblings.add(candidate);
            }
        }

        if (siblings.size() + 1 < minCluster) {
            return IncidentMatch.none();
        }

        Incident incident = Incident.open(
                ticket.getTenantId(), titleFor(ticket), category, String.join(" ", tokens));
        incident.absorb(orZero(ticket.getPriority()), now);
        for (Ticket sibling : siblings) {
            incident.absorb(orZero(sibling.getPriority()), now);
        }
        incidentRepository.save(incident);

        ticket.setIncident(incident);
        for (Ticket sibling : siblings) {
            sibling.setIncident(incident);
        }
        ticketRepository.saveAll(siblings);

        log.info("Opened incident {} for tenant {} with {} tickets",
                incident.getId(), incident.getTenantId(), incident.getTicketCount());
        return new IncidentMatch(incident, true, true, List.copyOf(siblings));
    }

    /** Close incidents that have gone quiet for a full window. */
    @Transactional
    public int closeStale() {
        Instant cutoff = Instant.now().minus(window.multipliedBy(3));
        List<Incident> stale = incidentRepository.findStale(cutoff);
        Instant now = Instant.now();
        stale.forEach(i -> i.resolve(now));
        incidentRepository.saveAll(stale);
        return stale.size();
    }

    /**
     * Keep the fingerprint representative as an incident grows, without letting
     * it sprawl: the incident's terms plus the new ticket's, capped.
     */
    private static String mergeSignature(String existing, List<String> tokens) {
        String merged = existing + " " + String.join(" ", tokens);
        return merged.length() > 2000 ? merged.substring(0, 2000) : merged;
    }

    private static String titleFor(Ticket ticket) {
        String basis = ticket.getSubject() != null && !ticket.getSubject().isBlank()
                ? ticket.getSubject()
                : ticket.getContent();
        String oneLine = basis.replaceAll("\\s+", " ").trim();
        return oneLine.length() > 120 ? oneLine.substring(0, 117) + "..." : oneLine;
    }

    private static int orZero(Integer value) {
        return value == null ? 0 : value;
    }
}
