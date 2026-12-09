package com.triage.service;

import com.triage.api.dto.CategorySlice;
import com.triage.api.dto.ChannelSlice;
import com.triage.api.dto.MetricsResponse;
import com.triage.domain.IncidentStatus;
import com.triage.domain.SlaState;
import com.triage.domain.TicketStatus;
import com.triage.repository.AlertLogRepository;
import com.triage.repository.AnalysisRepository;
import com.triage.repository.IncidentRepository;
import com.triage.repository.TicketRepository;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The dashboard's numbers — all scoped to one tenant, which the previous
 * version got wrong by mixing per-tenant feeds with global counters.
 *
 * <p>Two separate claims are reported, and they are not the same claim:
 * <ul>
 *   <li>{@code triageSuccessRate} — the pipeline processed the message without
 *       falling over. Says nothing about whether the answer was any good.
 *   <li>{@code categoryAccuracy} / {@code priorityAccuracy} — how often the AI
 *       agreed with a human who reviewed it. Null until somebody has reviewed
 *       something, because an unmeasured accuracy should read as "unknown",
 *       never as 100%.
 * </ul>
 */
@Service
public class MetricsService {

    /** Priority is a judgement call; within one point counts as agreement. */
    private final TicketRepository ticketRepository;
    private final AnalysisRepository analysisRepository;
    private final IncidentRepository incidentRepository;
    private final AlertLogRepository alertLogRepository;

    public MetricsService(
            TicketRepository ticketRepository,
            AnalysisRepository analysisRepository,
            IncidentRepository incidentRepository,
            AlertLogRepository alertLogRepository) {
        this.ticketRepository = ticketRepository;
        this.analysisRepository = analysisRepository;
        this.incidentRepository = incidentRepository;
        this.alertLogRepository = alertLogRepository;
    }

    @Transactional(readOnly = true)
    public MetricsResponse snapshot(String tenantId) {
        long total = ticketRepository.countByTenantId(tenantId);
        long analyzed = ticketRepository.countByTenantIdAndStatus(tenantId, TicketStatus.ANALYZED);
        long alerted = ticketRepository.countByTenantIdAndStatus(tenantId, TicketStatus.ACTIONED);
        long resolved = ticketRepository.countByTenantIdAndStatus(tenantId, TicketStatus.RESOLVED);
        long failed = ticketRepository.countByTenantIdAndStatus(tenantId, TicketStatus.FAILED);
        long triaged = analyzed + alerted + resolved;

        long analyses = analysisRepository.countForTenant(tenantId);
        long cacheHits = analysisRepository.countCacheHits(tenantId);

        long breached = ticketRepository.countByTenantIdAndSlaState(tenantId, SlaState.BREACHED);
        long warned = ticketRepository.countByTenantIdAndSlaState(tenantId, SlaState.WARNED);
        long met = ticketRepository.countByTenantIdAndSlaState(tenantId, SlaState.MET);
        long withDeadline = breached + warned + met
                + ticketRepository.countByTenantIdAndSlaState(tenantId, SlaState.PENDING);

        long reviewed = ticketRepository.countReviewed(tenantId);
        Double categoryAccuracy = reviewed == 0
                ? null
                : round(ticketRepository.countCategoryAgreements(tenantId) / (double) reviewed);
        Double priorityAccuracy = reviewed == 0
                ? null
                : round(ticketRepository.countPriorityAgreements(tenantId) / (double) reviewed);

        List<CategorySlice> categories = analysisRepository.countByCategory(tenantId).stream()
                .map(c -> new CategorySlice(c.getCategory(), c.getCount()))
                .toList();
        List<ChannelSlice> channels = ticketRepository.countByChannel(tenantId).stream()
                .map(c -> new ChannelSlice(c.getChannel(), c.getCount()))
                .toList();

        return new MetricsResponse(
                total,
                triaged,
                alerted,
                failed,
                rate(triaged, total),
                cacheHits,
                rate(cacheHits, analyses),
                round(Optional.ofNullable(ticketRepository.averagePriority(tenantId)).orElse(0.0)),
                incidentRepository.countByTenantIdAndStatus(tenantId, IncidentStatus.OPEN),
                incidentRepository.countByTenantIdAndStatus(tenantId, IncidentStatus.OPEN)
                        + incidentRepository.countByTenantIdAndStatus(tenantId, IncidentStatus.RESOLVED),
                breached,
                warned,
                met,
                rate(breached, withDeadline),
                reviewed,
                categoryAccuracy,
                priorityAccuracy,
                alertLogRepository.countByTenantId(tenantId),
                ticketRepository.sumRedactions(tenantId),
                categories,
                channels);
    }

    private static double rate(long part, long whole) {
        return whole == 0 ? 0 : round(part / (double) whole);
    }

    private static double round(double value) {
        return Math.round(value * 1000.0) / 1000.0;
    }
}
