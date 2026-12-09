package com.erdem.triage.api.dto;

import java.util.List;

/** Aggregate pipeline health for the dashboard. Rates are fractions in [0,1]. */
public record MetricsResponse(
        long totalIngested,
        long analyzed,
        long actioned,
        long failed,
        long cacheHits,
        double cacheHitRate,
        double analysisSuccessRate,
        double averageUrgency,
        long actionsSucceeded,
        long actionsFailed,
        List<CategorySlice> categories) {}
