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
 * <p>An incident is identified by a fingerprint: the combined vocabulary of
 * every message in it. A new message joins when it resembles that fingerprint.
 * Crucially, the fingerprint grows as the incident grows, and every time it
 * grows the loose messages from the same window are reconsidered — the
 * earliest reports of an outage are usually the most differently worded, and a
 * single pass leaves them stranded outside the incident they started.
 */
@Service
public class IncidentDetector {

    private static final Logger log = LoggerFactory.getLogger(IncidentDetector.class);

    /** Never scan more than this many recent tickets when looking for a cluster. */
    private static final int SCAN_LIMIT = 200;

    /**
     * How many times a fingerprint may widen and re-scan. Bounded because
     * matching is transitive: left to run freely, a chain of loosely-related
     * messages could walk from one topic to an unrelated one.
     */
    private static final int MAX_EXPANSION_ROUNDS = 4;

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
            if (score < threshold) {
                continue;
            }

            String signature = mergeSignature(open.getSignature(), tokens);
            open.absorb(orZero(ticket.getPriority()), now);
            ticket.setIncident(open);

            // The incident now knows more words than it did a moment ago, so
            // messages it could not recognise before get another hearing.
            List<Ticket> late = expand(ticket, signature, since);
            for (Ticket absorbed : late) {
                absorbed.setIncident(open);
                open.absorb(orZero(absorbed.getPriority()), now);
                signature = mergeSignature(signature, similarity.tokenize(absorbed.getContent()));
            }
            open.setSignature(signature);
            incidentRepository.save(open);
            ticketRepository.saveAll(late);

            log.debug("Ticket {} joined incident {} (similarity {}), pulling in {} more",
                    ticket.getId(), open.getId(), score, late.size());
            return new IncidentMatch(open, false, false, late);
        }

        // 2. Otherwise: are there enough similar loose tickets to call it one?
        List<Ticket> siblings = similarTo(tokens, ticket, since);
        if (siblings.size() + 1 < minCluster) {
            return IncidentMatch.none();
        }

        String signature = String.join(" ", tokens);
        for (Ticket sibling : siblings) {
            signature = mergeSignature(signature, similarity.tokenize(sibling.getContent()));
        }
        for (Ticket extra : expand(ticket, signature, since, siblings)) {
            siblings.add(extra);
            signature = mergeSignature(signature, similarity.tokenize(extra.getContent()));
        }

        Incident incident = Incident.open(
                ticket.getTenantId(), titleFor(ticket), category, signature);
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

    /** Ungrouped tickets in the window that resemble the given tokens. */
    private List<Ticket> similarTo(List<String> tokens, Ticket self, Instant since) {
        List<Ticket> matches = new ArrayList<>();
        for (Ticket candidate : ticketRepository.findUngroupedSince(
                self.getTenantId(), since, PageRequest.of(0, SCAN_LIMIT))) {
            if (candidate.getId().equals(self.getId())) {
                continue;
            }
            if (similarity.similarity(tokens, similarity.tokenize(candidate.getContent()))
                    >= threshold) {
                matches.add(candidate);
            }
        }
        return matches;
    }

    private List<Ticket> expand(Ticket self, String signature, Instant since) {
        return expand(self, signature, since, List.of());
    }

    /**
     * Repeatedly match loose tickets against the fingerprint, folding each new
     * match's vocabulary back in, until a round adds nothing.
     */
    private List<Ticket> expand(
            Ticket self, String signature, Instant since, List<Ticket> alreadyTaken) {
        List<Ticket> found = new ArrayList<>();
        String current = signature;

        for (int round = 0; round < MAX_EXPANSION_ROUNDS; round++) {
            List<String> signatureTokens = similarity.tokenize(current);
            List<Ticket> added = new ArrayList<>();

            for (Ticket candidate : similarTo(signatureTokens, self, since)) {
                if (contains(alreadyTaken, candidate) || contains(found, candidate)) {
                    continue;
                }
                added.add(candidate);
            }
            if (added.isEmpty()) {
                return found;
            }
            for (Ticket ticket : added) {
                current = mergeSignature(current, similarity.tokenize(ticket.getContent()));
            }
            found.addAll(added);
        }
        return found;
    }

    /** Identity by id: JPA entities do not override equals. */
    private static boolean contains(List<Ticket> tickets, Ticket ticket) {
        return tickets.stream().anyMatch(t -> t.getId().equals(ticket.getId()));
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
        return merged.length() > 4000 ? merged.substring(0, 4000) : merged;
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
