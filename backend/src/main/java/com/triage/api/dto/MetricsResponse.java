package com.triage.api.dto;

import java.util.List;

/**
 * Pipeline health for the dashboard. Every rate is a fraction in [0,1].
 *
 * <p>Note the two different meanings of "working": {@code triageSuccessRate}
 * says the pipeline did not fall over, while {@code categoryAccuracy} and
 * {@code priorityAccuracy} say the AI was actually right, measured against
 * agents' corrections. Conflating the two is how AI projects claim 99%.
 */
public record MetricsResponse(
        long totalTickets,
        long triaged,
        long alerted,
        long failed,
        double triageSuccessRate,
        long cacheHits,
        double cacheHitRate,
        double averagePriority,
        long openIncidents,
        long totalIncidents,
        long slaBreached,
        long slaWarned,
        long slaMet,
        double slaBreachRate,
        long reviewed,
        Double categoryAccuracy,
        Double priorityAccuracy,
        long alertsSent,
        long piiMasked,
        List<CategorySlice> categories,
        List<ChannelSlice> channels) {}
